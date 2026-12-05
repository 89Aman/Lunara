import Fastify, { type FastifyInstance } from 'fastify';
import type { TokenVerifier } from './auth/jwt.js';
import type { TrackerRepository } from './db/repository.js';
import { createLoggerOptions } from './logger.js';
import { createSlidingWindowRateLimiter, type RateLimiter } from './middleware/rate-limit.js';
import { registerV1Routes } from './routes/v1.js';
import type { AuthAdminClient } from './services/auth-admin.js';
import type { StorageClient } from './services/storage.js';

export interface BuildAppOptions {
  repository: TrackerRepository;
  tokenVerifier: TokenVerifier;
  storage?: StorageClient | null;
  authAdmin?: AuthAdminClient | null;
  logLevel?: 'fatal' | 'error' | 'warn' | 'info' | 'debug' | 'trace' | 'silent';
  loggerStream?: NodeJS.WritableStream;
  shareInviteTtlHours?: number;
  exportTtlHours?: number;
  freshAuthMaxAgeSeconds?: number;
  shareCreateLimiter?: RateLimiter;
  shareRedeemLimiter?: RateLimiter;
  rateLimitShareCreateMax?: number;
  rateLimitShareCreateWindowMs?: number;
  rateLimitShareRedeemMax?: number;
  rateLimitShareRedeemWindowMs?: number;
  now?: () => Date;
}

export async function buildApp(options: BuildAppOptions): Promise<FastifyInstance> {
  const loggerOptions = createLoggerOptions(options.logLevel ?? 'info');
  const loggerConfig = options.loggerStream
    ? { ...loggerOptions, stream: options.loggerStream }
    : loggerOptions;

  const app = Fastify({
    logger: loggerConfig,
    bodyLimit: 64 * 1024
  });

  app.get('/healthz', async (_request, reply) => {
    return reply.code(200).send({ status: 'ok' });
  });

  const nowDateFn = options.now ?? (() => new Date());
  const nowMsFn = () => nowDateFn().getTime();

  const shareCreateLimiter =
    options.shareCreateLimiter ??
    createSlidingWindowRateLimiter({
      maxRequests: options.rateLimitShareCreateMax ?? 10,
      windowMs: options.rateLimitShareCreateWindowMs ?? 3_600_000,
      now: nowMsFn
    });

  const shareRedeemLimiter =
    options.shareRedeemLimiter ??
    createSlidingWindowRateLimiter({
      maxRequests: options.rateLimitShareRedeemMax ?? 15,
      windowMs: options.rateLimitShareRedeemWindowMs ?? 3_600_000,
      now: nowMsFn
    });

  await app.register(
    async (v1App) => {
      await registerV1Routes(v1App, {
        repository: options.repository,
        tokenVerifier: options.tokenVerifier,
        storage: options.storage ?? null,
        authAdmin: options.authAdmin ?? null,
        shareCreateLimiter,
        shareRedeemLimiter,
        shareInviteTtlHours: options.shareInviteTtlHours ?? 24,
        exportTtlHours: options.exportTtlHours ?? 24,
        freshAuthMaxAgeSeconds: options.freshAuthMaxAgeSeconds ?? 300,
        now: nowDateFn
      });
    },
    { prefix: '/v1' }
  );

  return app;
}
