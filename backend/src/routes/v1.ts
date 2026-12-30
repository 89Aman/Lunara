import { randomUUID } from 'node:crypto';
import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import { z } from 'zod';
import { AiUnavailableError, ProviderManager } from '../ai/provider-manager.js';
import { buildLumiSystemPrompt, checkMedicalRedFlags, URGENT_MEDICAL_GUIDANCE } from '../ai/safety.js';
import { ChatSessionStore } from '../ai/session-store.js';
import { ProviderError, type CycleContext } from '../ai/types.js';
import { AuthError, isFreshAuth, type AuthUser, type TokenVerifier } from '../auth/jwt.js';
import { generateInviteToken, hashInviteToken } from '../auth/tokens.js';
import type { TrackerRepository } from '../db/repository.js';
import {
  addDays,
  compareLocalDates,
  diffDays,
  formatDateInTimeZone,
  isValidLocalDate,
  isValidTimeZone
} from '../domain/date.js';
import { computeForecast, FORECAST_MAX_STARTS } from '../domain/forecast.js';
import type { RateLimiter } from '../middleware/rate-limit.js';
import type { AuthAdminClient } from '../services/auth-admin.js';
import { purgeSingleAccount } from '../services/cleanup.js';
import {
  createHoroscopeService,
  ZODIAC_SIGNS,
  type HoroscopeService,
  type ZodiacSign
} from '../services/horoscope.js';
import type { StorageClient } from '../services/storage.js';
import { getWellnessFeed } from '../services/wellness.js';

declare module 'fastify' {
  interface FastifyRequest {
    authUser?: AuthUser;
  }
}

const uuidParamSchema = z.object({
  id: z.string().uuid()
});

const localDateSchema = z.string().refine(isValidLocalDate, {
  message: 'Must be a valid YYYY-MM-DD calendar date'
});

const dailyLogDateParamSchema = z.object({
  date: localDateSchema
});

const dailyLogQuerySchema = z.object({
  from: localDateSchema.optional(),
  to: localDateSchema.optional()
});

const dailyLogPutBodySchema = z.object({
  flow: z.number().int().min(0).max(4).default(0),
  pain: z.number().int().min(0).max(4).default(0),
  moodMask: z.number().int().min(0).max(1_073_741_823).default(0),
  symptomMask: z.number().int().min(0).max(1_073_741_823).default(0),
  customTags: z.array(z.string().trim().min(1).max(32)).max(10).default([]),
  note: z
    .string()
    .trim()
    .min(1, 'note must be at least 1 character when provided')
    .max(500, 'note must be at most 500 characters')
    .nullable()
    .default(null),
  expectedRevision: z.number().int().min(0),
  deleted: z.boolean().default(false)
});

const profileSettingsPatchBodySchema = z
  .object({
    irregularMode: z.boolean().optional(),
    usualCycleLength: z.number().int().min(15).max(90).nullable().optional(),
    timeZone: z
      .string()
      .trim()
      .refine(isValidTimeZone, {
        message: 'Must be a valid IANA time zone'
      })
      .optional()
  })
  .refine(
    (data) =>
      data.irregularMode !== undefined ||
      data.usualCycleLength !== undefined ||
      data.timeZone !== undefined,
    {
      message: 'At least one setting field must be provided'
    }
  );

const periodPutBodySchema = z
  .object({
    startsOn: localDateSchema,
    endsOn: localDateSchema.nullable().default(null),
    expectedRevision: z.number().int().min(0),
    deleted: z.boolean().default(false)
  })
  .refine(
    (data) => data.endsOn === null || compareLocalDates(data.endsOn, data.startsOn) >= 0,
    {
      message: 'endsOn must be on or after startsOn',
      path: ['endsOn']
    }
  );

const onboardingPutBodySchema = z.object({
  usualCycleLength: z.number().int().min(15).max(90).nullable(),
  startDate: localDateSchema.nullable(),
  timeZone: z
    .string()
    .trim()
    .refine(isValidTimeZone, {
      message: 'Must be a valid IANA time zone'
    })
    .optional()
});

const carePreferencesPutBodySchema = z.object({
  hiddenCategories: z.array(z.string().trim().min(1).max(64)).max(50)
});

const supportRequestSchema = z
  .string()
  .trim()
  .min(1, 'supportRequest must be at least 1 character when provided')
  .max(500, 'supportRequest must be at most 500 characters')
  .nullable()
  .default(null);

const shareCreateBodySchema = z
  .object({
    showWindow: z.boolean().default(false),
    showCare: z.boolean().default(false),
    supportRequest: supportRequestSchema
  })
  .refine((data) => data.showWindow || data.showCare || data.supportRequest !== null, {
    message: 'At least one field (showWindow, showCare, or supportRequest) must be selected'
  });

const shareUpdateBodySchema = z
  .object({
    showWindow: z.boolean().default(false),
    showCare: z.boolean().default(false),
    supportRequest: supportRequestSchema
  })
  .refine((data) => data.showWindow || data.showCare || data.supportRequest !== null, {
    message: 'At least one field (showWindow, showCare, or supportRequest) must be selected'
  });

const shareRedeemBodySchema = z.object({
  token: z.string().trim().min(16).max(256)
});

const horoscopeQuerySchema = z.object({
  sign: z
    .string()
    .trim()
    .toLowerCase()
    .refine((val): val is ZodiacSign => (ZODIAC_SIGNS as readonly string[]).includes(val), {
      message: 'Must be a valid zodiac sign'
    })
});

export interface V1RouteDependencies {
  repository: TrackerRepository;
  tokenVerifier: TokenVerifier;
  storage: StorageClient | null;
  authAdmin: AuthAdminClient | null;
  shareCreateLimiter: RateLimiter;
  shareRedeemLimiter: RateLimiter;
  shareInviteTtlHours: number;
  exportTtlHours: number;
  freshAuthMaxAgeSeconds: number;
  horoscopeService?: HoroscopeService;
  aiProviderManager?: ProviderManager;
  chatSessionStore?: ChatSessionStore;
  chatLimiter?: RateLimiter;
  now?: () => Date;
}

function formatSyncEtag(syncVersion: number): string {
  return `W/"v${syncVersion}"`;
}

function etagMatchesHeader(ifNoneMatch: string | string[] | undefined, etag: string): boolean {
  if (!ifNoneMatch) {
    return false;
  }
  const raw = Array.isArray(ifNoneMatch) ? ifNoneMatch.join(',') : ifNoneMatch;
  const normalizedTarget = etag.replace(/^W\//, '');
  return raw
    .split(',')
    .map((part) => part.trim())
    .some((candidate) => candidate === '*' || candidate.replace(/^W\//, '') === normalizedTarget);
}

function sendError(
  reply: FastifyReply,
  statusCode: number,
  code: string,
  message: string,
  extra?: Record<string, unknown>
): FastifyReply {
  return reply.code(statusCode).send({
    error: {
      code,
      message,
      ...extra
    }
  });
}

export async function registerV1Routes(
  app: FastifyInstance,
  deps: V1RouteDependencies
): Promise<void> {
  const nowFn = deps.now ?? (() => new Date());
  const horoscopeService =
    deps.horoscopeService ?? createHoroscopeService({ now: nowFn });
  const aiProviderManager =
    deps.aiProviderManager ?? new ProviderManager({ providers: [], now: nowFn });
  const chatSessionStore =
    deps.chatSessionStore ?? new ChatSessionStore({ now: nowFn });
  const chatLimiter = deps.chatLimiter ?? deps.shareCreateLimiter;

  app.addHook('preHandler', async (request: FastifyRequest, reply: FastifyReply) => {
    try {
      const user = await deps.tokenVerifier.verifyBearerHeader(request.headers.authorization);
      request.authUser = user;
    } catch (error) {
      if (error instanceof AuthError) {
        return sendError(reply, 401, error.code, error.message);
      }
      return sendError(reply, 401, 'UNAUTHORIZED', 'Authentication required');
    }
  });

  // GET /v1/horoscope - Daily zodiac horoscope with in-memory UTC-day cache and graceful fallback.
  app.get('/horoscope', async (request, reply) => {
    const queryResult = horoscopeQuerySchema.safeParse(request.query);
    if (!queryResult.success) {
      reply.header('Cache-Control', 'no-store');
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid zodiac sign', {
        issues: queryResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const horoscope = await horoscopeService.getDailyHoroscope(queryResult.data.sign);
    reply.header(
      'Cache-Control',
      horoscope.source === 'fallback' ? 'no-store' : 'private, max-age=3600'
    );
    return reply.code(200).send({ horoscope });
  });

  // GET /v1/bootstrap - Single-query owner state sync with ETag / 304 Not Modified support.
  app.get('/bootstrap', async (request, reply) => {
    const ownerId = request.authUser!.userId;
    const ifNoneMatch = request.headers['if-none-match'];

    if (ifNoneMatch) {
      const versionResult = await deps.repository.getOwnerSyncVersion(ownerId);
      if (versionResult.status === 'deletion_pending') {
        reply.header('Cache-Control', 'no-store');
        return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
      }

      const etag = formatSyncEtag(versionResult.syncVersion);
      if (etagMatchesHeader(ifNoneMatch, etag)) {
        reply.header('ETag', etag);
        reply.header('Cache-Control', 'private, no-cache');
        return reply.code(304).send();
      }
    }

    const dailyLogsSince = addDays(formatDateInTimeZone(nowFn(), 'UTC'), -180);
    const result = await deps.repository.getOwnerBootstrap(ownerId, { dailyLogsSince });

    if (result.status === 'deletion_pending') {
      reply.header('Cache-Control', 'no-store');
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    reply.header('ETag', formatSyncEtag(result.data.syncVersion));
    reply.header('Cache-Control', 'private, no-cache');
    return reply.code(200).send(result.data);
  });

  // PATCH /v1/profile/settings - Update irregularMode, usualCycleLength, or timeZone and bump syncVersion.
  app.patch('/profile/settings', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const bodyResult = profileSettingsPatchBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid profile settings payload', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const ownerId = request.authUser!.userId;
    const result = await deps.repository.updateProfileSettings({
      ownerId,
      irregularMode: bodyResult.data.irregularMode,
      usualCycleLength: bodyResult.data.usualCycleLength,
      timeZone: bodyResult.data.timeZone,
      now: nowFn()
    });

    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send({
      onboarding: result.onboarding,
      syncVersion: result.syncVersion
    });
  });

  // GET /v1/daily-logs - List owner daily check-in logs in a bounded date window (default 180d, max 400d).
  app.get('/daily-logs', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const queryResult = dailyLogQuerySchema.safeParse(request.query);
    if (!queryResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid daily logs date range', {
        issues: queryResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const todayUtc = formatDateInTimeZone(nowFn(), 'UTC');
    const to = queryResult.data.to ?? todayUtc;
    const from = queryResult.data.from ?? addDays(to, -180);

    if (compareLocalDates(to, from) < 0) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Query parameter "to" must be on or after "from"');
    }
    if (diffDays(to, from) > 400) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Date range must not exceed 400 days');
    }

    const ownerId = request.authUser!.userId;
    const result = await deps.repository.listOwnerDailyLogs(ownerId, { from, to });

    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send({ dailyLogs: result.dailyLogs });
  });

  // PUT /v1/daily-logs/:date - Atomic create, update, or tombstone daily check-in with optimistic concurrency.
  app.put('/daily-logs/:date', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const paramsResult = dailyLogDateParamSchema.safeParse(request.params);
    if (!paramsResult.success) {
      return sendError(reply, 400, 'INVALID_LOG_DATE', 'Log date must be a valid YYYY-MM-DD calendar date');
    }

    const bodyResult = dailyLogPutBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid daily log payload', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const ownerId = request.authUser!.userId;
    const uniqueTags = Array.from(new Set(bodyResult.data.customTags));
    const result = await deps.repository.upsertDailyLog({
      ownerId,
      logDate: paramsResult.data.date,
      flow: bodyResult.data.flow,
      pain: bodyResult.data.pain,
      moodMask: bodyResult.data.moodMask,
      symptomMask: bodyResult.data.symptomMask,
      customTags: uniqueTags,
      note: bodyResult.data.note,
      expectedRevision: bodyResult.data.expectedRevision,
      deleted: bodyResult.data.deleted,
      now: nowFn()
    });

    switch (result.status) {
      case 'deletion_pending':
        return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
      case 'conflict':
        return reply.code(409).send({
          error: {
            code: 'REVISION_CONFLICT',
            message: 'Daily log revision does not match current server state'
          },
          current: result.current
        });
      case 'created':
        return reply.code(201).send({
          dailyLog: result.dailyLog,
          syncVersion: result.syncVersion
        });
      case 'updated':
        return reply.code(200).send({
          dailyLog: result.dailyLog,
          syncVersion: result.syncVersion
        });
    }
  });

  // GET /v1/onboarding - Owner onboarding status and usual cycle length.
  app.get('/onboarding', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const ownerId = request.authUser!.userId;
    const result = await deps.repository.getOnboarding(ownerId);

    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send(result.onboarding);
  });

  // PUT /v1/onboarding - Transactionally complete onboarding exactly once while retaining prior starts.
  app.put('/onboarding', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const bodyResult = onboardingPutBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid onboarding payload', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const ownerId = request.authUser!.userId;
    const result = await deps.repository.completeOnboarding({
      ownerId,
      usualCycleLength: bodyResult.data.usualCycleLength,
      startDate: bodyResult.data.startDate,
      timeZone: bodyResult.data.timeZone,
      now: nowFn()
    });

    switch (result.status) {
      case 'deletion_pending':
        return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
      case 'already_completed':
        return sendError(
          reply,
          409,
          'ONBOARDING_ALREADY_COMPLETED',
          'Onboarding has already been completed'
        );
      case 'overlap':
        return sendError(
          reply,
          409,
          'OVERLAPPING_PERIOD',
          'Onboarding startDate overlaps an existing active period'
        );
      case 'completed':
        return reply.code(200).send(result.onboarding);
    }
  });

  // GET /v1/care/preferences - Owner care category preferences.
  app.get('/care/preferences', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const ownerId = request.authUser!.userId;
    const result = await deps.repository.getCarePreferences(ownerId);

    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send(result.preferences);
  });

  // PUT /v1/care/preferences - Update hidden care categories for owner.
  app.put('/care/preferences', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const bodyResult = carePreferencesPutBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid care preferences payload', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const ownerId = request.authUser!.userId;
    const result = await deps.repository.updateCarePreferences({
      ownerId,
      hiddenCategories: bodyResult.data.hiddenCategories,
      now: nowFn()
    });

    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send(result.preferences);
  });

  // GET /v1/periods - Owner snapshot including revisions and tombstones.
  app.get('/periods', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const ownerId = request.authUser!.userId;
    const result = await deps.repository.listOwnerPeriods(ownerId);

    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send({ periods: result.periods });
  });

  // PUT /v1/periods/:id - Atomic create, edit, or tombstone with optimistic revision check.
  app.put('/periods/:id', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const paramsResult = uuidParamSchema.safeParse(request.params);
    if (!paramsResult.success) {
      return sendError(reply, 400, 'INVALID_PERIOD_ID', 'Period id must be a valid UUID');
    }

    const bodyResult = periodPutBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid period payload', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const ownerId = request.authUser!.userId;
    const result = await deps.repository.upsertPeriod({
      id: paramsResult.data.id,
      ownerId,
      startsOn: bodyResult.data.startsOn,
      endsOn: bodyResult.data.endsOn,
      expectedRevision: bodyResult.data.expectedRevision,
      deleted: bodyResult.data.deleted
    });

    switch (result.status) {
      case 'deletion_pending':
        return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
      case 'conflict':
        return reply.code(409).send({
          error: {
            code: 'REVISION_CONFLICT',
            message: 'Period revision does not match current server state'
          },
          current: result.current
        });
      case 'overlap':
        return sendError(
          reply,
          409,
          'OVERLAPPING_PERIOD',
          'Period dates overlap an existing active period'
        );
      case 'created':
        return reply.code(201).send({ period: result.period });
      case 'updated':
        return reply.code(200).send({ period: result.period });
    }
  });

  // GET /v1/forecast - Derived forecast from latest confirmed starts and optional usual cycle length.
  app.get('/forecast', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const ownerId = request.authUser!.userId;
    const inputsResult = await deps.repository.getOwnerForecastInputs(ownerId, FORECAST_MAX_STARTS);

    if (inputsResult.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    const forecast = computeForecast(inputsResult.starts, inputsResult.usualCycleLength);
    return reply.code(200).send({ forecast });
  });

  // GET /v1/shares - List owner's active and pending (unrevoked) shares.
  app.get('/shares', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const ownerId = request.authUser!.userId;
    const result = await deps.repository.listOwnerShares(ownerId);

    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send({ shares: result.shares });
  });

  // POST /v1/shares - Create invite returning 256-bit token once and storing SHA-256 digest.
  app.post('/shares', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const ownerId = request.authUser!.userId;

    const rate = deps.shareCreateLimiter.consume(ownerId);
    if (!rate.allowed) {
      reply.header('Retry-After', String(rate.retryAfterSeconds));
      return sendError(reply, 429, 'RATE_LIMITED', 'Too many share invitations created');
    }

    const bodyResult = shareCreateBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid share configuration', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const { rawToken, digest } = generateInviteToken();
    const expiresAt = new Date(nowFn().getTime() + deps.shareInviteTtlHours * 3_600_000);

    const created = await deps.repository.createShare({
      ownerId,
      inviteDigest: digest,
      expiresAt,
      showWindow: bodyResult.data.showWindow,
      showCare: bodyResult.data.showCare,
      supportRequest: bodyResult.data.supportRequest
    });

    if (created.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(201).send({
      share: created.share,
      inviteToken: rawToken
    });
  });

  // POST /v1/shares/redeem - Atomically assign verified partner to an unclaimed, valid invite.
  app.post('/shares/redeem', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const partnerId = request.authUser!.userId;

    const rate = deps.shareRedeemLimiter.consume(partnerId);
    if (!rate.allowed) {
      reply.header('Retry-After', String(rate.retryAfterSeconds));
      return sendError(reply, 429, 'RATE_LIMITED', 'Too many share redemption attempts');
    }

    const bodyResult = shareRedeemBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid invite token payload');
    }

    const inviteDigest = hashInviteToken(bodyResult.data.token);
    const redeemed = await deps.repository.redeemShare({
      partnerId,
      inviteDigest,
      now: nowFn()
    });

    switch (redeemed.status) {
      case 'deletion_pending':
        return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
      case 'already_connected':
        return sendError(
          reply,
          409,
          'ALREADY_CONNECTED',
          'An active share connection already exists with this owner'
        );
      case 'unavailable':
        return sendError(
          reply,
          404,
          'INVITE_UNAVAILABLE',
          'Invite token is invalid, expired, revoked, or already claimed'
        );
      case 'redeemed':
        return reply.code(200).send({
          share: {
            id: redeemed.share.id,
            showWindow: redeemed.share.showWindow,
            showCare: redeemed.share.showCare,
            supportRequest: redeemed.share.supportRequest
          }
        });
    }
  });

  // PATCH /v1/shares/:id - Owner changes allowed fields on an active/pending share.
  app.patch('/shares/:id', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const paramsResult = uuidParamSchema.safeParse(request.params);
    if (!paramsResult.success) {
      return sendError(reply, 400, 'INVALID_SHARE_ID', 'Share id must be a valid UUID');
    }

    const bodyResult = shareUpdateBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid share update payload', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const ownerId = request.authUser!.userId;
    const updated = await deps.repository.updateShare({
      shareId: paramsResult.data.id,
      ownerId,
      showWindow: bodyResult.data.showWindow,
      showCare: bodyResult.data.showCare,
      supportRequest: bodyResult.data.supportRequest
    });

    switch (updated.status) {
      case 'deletion_pending':
        return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
      case 'not_found':
        return sendError(reply, 404, 'SHARE_NOT_FOUND', 'Active share not found');
      case 'updated':
        return reply.code(200).send({ share: updated.share });
    }
  });

  // DELETE /v1/shares/:id - Owner revokes or active partner leaves.
  app.delete('/shares/:id', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const paramsResult = uuidParamSchema.safeParse(request.params);
    if (!paramsResult.success) {
      return sendError(reply, 400, 'INVALID_SHARE_ID', 'Share id must be a valid UUID');
    }

    const actingUserId = request.authUser!.userId;
    const result = await deps.repository.revokeShare({
      shareId: paramsResult.data.id,
      actingUserId,
      now: nowFn()
    });

    if (result.status === 'not_found') {
      return sendError(reply, 404, 'SHARE_NOT_FOUND', 'Active share not found');
    }

    return reply.code(200).send({
      id: result.id,
      revokedAt: result.revokedAt
    });
  });

  // GET /v1/shared - List active shares where the authenticated user is the partner.
  app.get('/shared', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const partnerId = request.authUser!.userId;
    const result = await deps.repository.listPartnerShares(partnerId);
    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send({ shares: result.shares });
  });

  // GET /v1/shared/:id - Partner view projecting only permitted fields in one transaction.
  app.get('/shared/:id', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const paramsResult = uuidParamSchema.safeParse(request.params);
    if (!paramsResult.success) {
      return sendError(reply, 400, 'INVALID_SHARE_ID', 'Share id must be a valid UUID');
    }

    const partnerId = request.authUser!.userId;
    const result = await deps.repository.getSharedView({
      shareId: paramsResult.data.id,
      partnerId
    });

    if (result.status === 'not_found') {
      return sendError(reply, 404, 'SHARED_VIEW_UNAVAILABLE', 'Shared view is not available');
    }

    return reply.code(200).send({
      shared: result.view
    });
  });

  // GET /v1/shared/:id/care - Partner care status and filtered products without any health dates.
  app.get('/shared/:id/care', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const paramsResult = uuidParamSchema.safeParse(request.params);
    if (!paramsResult.success) {
      return sendError(reply, 400, 'INVALID_SHARE_ID', 'Share id must be a valid UUID');
    }

    const partnerId = request.authUser!.userId;
    const result = await deps.repository.getSharedCare({
      shareId: paramsResult.data.id,
      partnerId,
      now: nowFn()
    });

    if (result.status === 'not_found') {
      return sendError(reply, 404, 'SHARED_VIEW_UNAVAILABLE', 'Shared view is not available');
    }

    return reply.code(200).send(result.care);
  });

  // POST /v1/exports - Serialize owner history to private Storage, serialized with account deletion.
  app.post('/exports', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    if (!deps.storage) {
      return sendError(reply, 503, 'STORAGE_UNAVAILABLE', 'Export storage worker is not configured');
    }

    const ownerId = request.authUser!.userId;
    const now = nowFn();
    const expiresAt = new Date(now.getTime() + deps.exportTtlHours * 3_600_000).toISOString();

    const exportRun = await deps.repository.runOwnerExport(ownerId, async (snapshot) => {
      const activeStarts = snapshot.periods
        .filter((p) => !p.deleted)
        .map((p) => p.startsOn);
      const forecast = computeForecast(activeStarts, snapshot.usualCycleLength);

      const payload = JSON.stringify({
        schemaVersion: 1,
        exportedAt: now.toISOString(),
        expiresAt,
        periods: snapshot.periods.map((p) => ({
          id: p.id,
          startsOn: p.startsOn,
          endsOn: p.endsOn,
          revision: p.revision,
          deleted: p.deleted
        })),
        dailyLogs: snapshot.dailyLogs.map((d) => ({
          logDate: d.logDate,
          flow: d.flow,
          pain: d.pain,
          moodMask: d.moodMask,
          symptomMask: d.symptomMask,
          customTags: d.customTags,
          note: d.note,
          revision: d.revision,
          deleted: d.deleted,
          updatedAt: d.updatedAt
        })),
        forecast
      });

      const objectPath = await deps.storage!.uploadOwnerExport(ownerId, payload, now);
      return {
        bucket: deps.storage!.bucket,
        objectPath,
        expiresAt
      };
    });

    if (exportRun.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(201).send({
      export: exportRun.value
    });
  });

  // GET /v1/wellness - Curated caring tips, women's health articles, and suggestions.
  app.get('/wellness', async (_request, reply) => {
    reply.header('Cache-Control', 'private, max-age=3600');
    return reply.code(200).send({
      wellness: getWellnessFeed()
    });
  });

  const feedbackPostBodySchema = z.object({
    category: z.enum(['bug', 'error', 'suggestion']).default('bug'),
    message: z.string().trim().min(3).max(2000),
    screenName: z.string().trim().max(80).optional(),
    appVersion: z.string().trim().max(40).optional(),
    deviceInfo: z.string().trim().max(160).optional(),
    screenshotBase64: z.string().max(3_000_000).optional(),
    screenshotMimeType: z.enum(['image/jpeg', 'image/png']).default('image/jpeg')
  });

  // POST /v1/feedback - Store user bug/feedback report and optional screenshot in private feedback bucket.
  app.post('/feedback', { bodyLimit: 4 * 1024 * 1024 }, async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    if (!deps.storage) {
      return sendError(reply, 503, 'FEEDBACK_STORAGE_UNAVAILABLE', 'Feedback storage is not configured');
    }

    const userId = request.authUser!.userId;
    const rate = deps.shareCreateLimiter.consume(`feedback:${userId}`);
    if (!rate.allowed) {
      reply.header('Retry-After', String(rate.retryAfterSeconds));
      return sendError(reply, 429, 'RATE_LIMITED', 'Too many feedback submissions');
    }

    const bodyResult = feedbackPostBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid feedback report', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    let screenshot: { bytes: Uint8Array; mimeType: 'image/jpeg' | 'image/png' } | undefined;
    if (bodyResult.data.screenshotBase64 && bodyResult.data.screenshotBase64.trim().length > 0) {
      const cleaned = bodyResult.data.screenshotBase64.replace(/^data:image\/(png|jpeg);base64,/i, '').trim();
      const decoded = Buffer.from(cleaned, 'base64');
      if (decoded.byteLength === 0 || decoded.byteLength > 2 * 1024 * 1024) {
        return sendError(reply, 400, 'INVALID_SCREENSHOT', 'Screenshot must be a valid image under 2 MB');
      }
      screenshot = {
        bytes: decoded,
        mimeType: bodyResult.data.screenshotMimeType
      };
    }

    const feedbackId = randomUUID();
    const now = nowFn();
    const reportJson = JSON.stringify({
      id: feedbackId,
      userId,
      receivedAt: now.toISOString(),
      category: bodyResult.data.category,
      message: bodyResult.data.message,
      screenName: bodyResult.data.screenName ?? null,
      appVersion: bodyResult.data.appVersion ?? null,
      deviceInfo: bodyResult.data.deviceInfo ?? null,
      hasScreenshot: Boolean(screenshot)
    });

    const uploaded = await deps.storage.uploadFeedback(userId, feedbackId, reportJson, screenshot, now);
    return reply.code(201).send({
      feedback: {
        id: feedbackId,
        bucket: deps.storage.feedbackBucket,
        receivedAt: now.toISOString(),
        hasScreenshot: uploaded.screenshotPath !== null
      }
    });
  });

  // GET /v1/health - Authenticated service health including AI provider summary.
  app.get('/health', async (_request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const aiHealth = aiProviderManager.getHealth();
    return reply.code(200).send({
      status: 'ok',
      ai: {
        status: aiHealth.status,
        configuredProviders: aiHealth.configuredProviders
      }
    });
  });

  // GET /v1/chat/health - Authenticated AI provider health and token usage metrics.
  app.get('/chat/health', async (_request, reply) => {
    reply.header('Cache-Control', 'no-store');
    return reply.code(200).send(aiProviderManager.getHealth());
  });

  // POST /v1/chat/session - Create an ephemeral user-scoped Lumi chat session.
  app.post('/chat/session', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const userId = request.authUser!.userId;
    const rate = chatLimiter.consume(`chat-session:${userId}`);
    if (!rate.allowed) {
      reply.header('Retry-After', String(rate.retryAfterSeconds));
      return sendError(reply, 429, 'RATE_LIMITED', 'Too many chat session requests');
    }

    const session = chatSessionStore.createSession(userId);
    return reply.code(201).send({
      session: {
        id: session.id,
        createdAt: session.createdAt,
        expiresAt: session.expiresAt,
        maxTurns: chatSessionStore.maxTurnsPerSession
      }
    });
  });

  const cycleContextSchema = z.object({
    phase: z.string().trim().min(1).max(64).optional(),
    cycleDay: z.number().int().min(1).max(120).optional(),
    delayedDays: z.number().int().min(0).max(180).optional(),
    usualCycleLength: z.number().int().min(15).max(90).optional(),
    irregularMode: z.boolean().optional(),
    activePeriod: z.boolean().optional(),
    latestPeriodStart: localDateSchema.optional(),
    predictedNextStart: localDateSchema.optional(),
    medianCycleLength: z.number().int().min(15).max(90).optional(),
    recentLogsSummary: z.string().trim().min(1).max(240).optional(),
    personalType: z.string().trim().min(1).max(64).optional(),
    zodiacSign: z.string().trim().min(1).max(32).optional()
  });

  const chatPostBodySchema = z.object({
    message: z.string().trim().min(1).max(2000),
    sessionId: z.string().uuid().optional(),
    includeAccountContext: z.boolean().optional(),
    cycleContext: cycleContextSchema.optional()
  });

  // POST /v1/chat - Send a message to Lumi using provider-agnostic failover and safety checks.
  app.post('/chat', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const userId = request.authUser!.userId;
    const rate = chatLimiter.consume(`chat:${userId}`);
    if (!rate.allowed) {
      reply.header('Retry-After', String(rate.retryAfterSeconds));
      return sendError(reply, 429, 'RATE_LIMITED', 'Too many chat requests');
    }

    const bodyResult = chatPostBodySchema.safeParse(request.body);
    if (!bodyResult.success) {
      return sendError(reply, 400, 'VALIDATION_ERROR', 'Invalid chat request', {
        issues: bodyResult.error.issues.map((i) => ({
          path: i.path.join('.'),
          message: i.message
        }))
      });
    }

    const {
      message,
      sessionId: requestedSessionId,
      includeAccountContext,
      cycleContext
    } = bodyResult.data;
    const session = requestedSessionId
      ? chatSessionStore.getSession(userId, requestedSessionId)
      : chatSessionStore.createSession(userId);

    if (!session) {
      return sendError(reply, 404, 'CHAT_SESSION_NOT_FOUND', 'Chat session not found or expired');
    }

    const redFlag = checkMedicalRedFlags(message);

    if (!aiProviderManager.hasConfiguredProviders()) {
      return sendError(reply, 503, 'AI_PROVIDER_UNAVAILABLE', 'No AI providers are configured', {
        redFlag
      });
    }

    let resolvedContext: CycleContext | undefined;
    if (includeAccountContext === false) {
      resolvedContext = undefined;
    } else {
      resolvedContext = cycleContext ? { ...cycleContext } : undefined;
      if (includeAccountContext === true) {
        try {
          const todayIso = formatDateInTimeZone(nowFn(), 'UTC');
          const logsSince = addDays(todayIso, -7);
          const bootstrap = await deps.repository.getOwnerBootstrap(userId, {
            dailyLogsSince: logsSince
          });
          if (bootstrap.status === 'ok') {
            const activePeriods = bootstrap.data.periods
              .filter((p) => !p.deleted)
              .sort((a, b) => compareLocalDates(b.startsOn, a.startsOn));
            const latest = activePeriods[0];
            const isPeriodActive = latest
              ? latest.endsOn === null || compareLocalDates(latest.endsOn, todayIso) >= 0
              : false;
            const forecast = bootstrap.data.forecast;
            const serverCycleDay =
              latest && diffDays(todayIso, latest.startsOn) + 1 >= 1 && diffDays(todayIso, latest.startsOn) + 1 <= 120
                ? diffDays(todayIso, latest.startsOn) + 1
                : undefined;
            const serverDelayedDays =
              forecast.status === 'ready' && !isPeriodActive
                ? Math.max(0, diffDays(todayIso, forecast.predictedStartOn))
                : undefined;
            const recentLogs = bootstrap.data.dailyLogs
              .filter((l) => !l.deleted)
              .sort((a, b) => compareLocalDates(b.logDate, a.logDate))
              .slice(0, 3)
              .map((l) => {
                const tags = l.customTags.slice(0, 3).join(',');
                return `${l.logDate}(f${l.flow}/p${l.pain}${tags ? `/${tags}` : ''})`;
              })
              .join('; ')
              .slice(0, 240);

            resolvedContext = {
              ...(resolvedContext ?? {}),
              activePeriod: isPeriodActive,
              ...(latest ? { latestPeriodStart: latest.startsOn } : {}),
              ...(forecast.status === 'ready'
                ? {
                    predictedNextStart: forecast.predictedStartOn,
                    medianCycleLength: forecast.medianIntervalDays
                  }
                : {}),
              ...(serverCycleDay !== undefined ? { cycleDay: serverCycleDay } : {}),
              ...(serverDelayedDays !== undefined ? { delayedDays: serverDelayedDays } : {}),
              ...(bootstrap.data.onboarding.usualCycleLength !== null
                ? { usualCycleLength: bootstrap.data.onboarding.usualCycleLength }
                : {}),
              irregularMode: bootstrap.data.onboarding.irregularMode,
              ...(recentLogs ? { recentLogsSummary: recentLogs } : {})
            };
          }
        } catch {
          // Non-fatal: fall back to client-supplied cycleContext if repository hydration fails.
        }
      }
    }

    const systemPrompt = buildLumiSystemPrompt(resolvedContext);
    const history = chatSessionStore.toChatMessages(session);

    try {
      const result = await aiProviderManager.generate({
        systemPrompt,
        messages: [...history, { role: 'user', content: message }]
      });

      const replyText =
        redFlag.triggered && !result.text.toLowerCase().includes('urgent medical')
          ? `${URGENT_MEDICAL_GUIDANCE}\n\n${result.text}`
          : result.text;

      const updated = chatSessionStore.appendTurn(userId, session.id, message, replyText);

      return reply.code(200).send({
        sessionId: session.id,
        reply: replyText,
        provider: result.provider,
        model: result.model,
        turnCount: updated?.turns.length ?? session.turns.length,
        redFlag,
        usage: {
          promptTokens: result.usage?.promptTokens ?? 0,
          completionTokens: result.usage?.completionTokens ?? 0,
          totalTokens: result.usage?.totalTokens ?? 0
        }
      });
    } catch (error) {
      if (error instanceof AiUnavailableError) {
        return sendError(reply, 503, 'AI_PROVIDER_UNAVAILABLE', error.message, { redFlag });
      }
      if (error instanceof ProviderError && error.isValidationOrSafetyRefusal) {
        return sendError(reply, 400, error.code, 'Request could not be processed safely');
      }
      request.log.error({ err: error }, 'Unexpected AI chat error');
      return sendError(reply, 503, 'AI_PROVIDER_UNAVAILABLE', 'AI service temporarily unavailable');
    }
  });

  // DELETE /v1/account - Require fresh auth, mark deletion pending, delete Storage then Auth user.
  app.delete('/account', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const authUser = request.authUser!;
    const now = nowFn();

    if (!isFreshAuth(authUser, deps.freshAuthMaxAgeSeconds, now.getTime())) {
      return sendError(
        reply,
        401,
        'REAUTHENTICATION_REQUIRED',
        'Fresh authentication is required to delete your account'
      );
    }

    await deps.repository.markAccountDeletionPending(authUser.userId, now);

    if (!deps.storage || !deps.authAdmin) {
      return reply.code(202).send({
        status: 'deletion_pending'
      });
    }

    try {
      await purgeSingleAccount(authUser.userId, {
        repository: deps.repository,
        storage: deps.storage,
        authAdmin: deps.authAdmin
      });
      return reply.code(200).send({
        status: 'deleted'
      });
    } catch (error) {
      request.log.error({ err: error }, 'Account purge deferred to cleanup job');
      return reply.code(202).send({
        status: 'deletion_pending'
      });
    }
  });
}
