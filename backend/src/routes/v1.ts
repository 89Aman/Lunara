import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import { z } from 'zod';
import { AuthError, isFreshAuth, type AuthUser, type TokenVerifier } from '../auth/jwt.js';
import { generateInviteToken, hashInviteToken } from '../auth/tokens.js';
import type { TrackerRepository } from '../db/repository.js';
import { compareLocalDates, isValidLocalDate, isValidTimeZone } from '../domain/date.js';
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
  now?: () => Date;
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

  // GET /v1/bootstrap - Batched single-transaction owner state sync.
  app.get('/bootstrap', async (request, reply) => {
    reply.header('Cache-Control', 'no-store');
    const ownerId = request.authUser!.userId;
    const result = await deps.repository.getOwnerBootstrap(ownerId);

    if (result.status === 'deletion_pending') {
      return sendError(reply, 403, 'ACCOUNT_DELETION_PENDING', 'Account deletion is in progress');
    }

    return reply.code(200).send(result.data);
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
