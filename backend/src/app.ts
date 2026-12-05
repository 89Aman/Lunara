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
  androidAppPackageName?: string | undefined;
  androidAppSha256CertFingerprints?: string[];
  inviteFallbackDownloadUrl?: string | undefined;
  appPublicName?: string;
  now?: () => Date;
}

function escapeHtml(value: string): string {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function renderInviteFallbackHtml(appName: string, downloadUrl?: string): string {
  const safeName = escapeHtml(appName);
  const actionBlock = downloadUrl
    ? `<p><a class="cta" href="${escapeHtml(downloadUrl)}" rel="noopener noreferrer">Get ${safeName} for Android</a></p>`
    : '';

  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <meta name="referrer" content="no-referrer" />
  <title>${safeName} Invite</title>
  <style>
    body { font-family: system-ui, -apple-system, sans-serif; margin: 0; padding: 2rem; background: #faf9f7; color: #1f1f24; }
    main { max-width: 28rem; margin: 4rem auto; padding: 2rem; background: #ffffff; border: 1px solid #e6e4e0; border-radius: 12px; }
    h1 { margin: 0 0 0.75rem; font-size: 1.35rem; }
    p { line-height: 1.5; color: #4a4a55; }
    .cta { display: inline-block; margin-top: 0.75rem; padding: 0.65rem 1.1rem; border-radius: 8px; background: #1f1f24; color: #ffffff; text-decoration: none; font-weight: 600; }
  </style>
</head>
<body>
  <main>
    <h1>Open this invite in ${safeName}</h1>
    <p>This link connects a partner share inside the ${safeName} Android app. Install or open the app on your Android device to accept the invite.</p>
    ${actionBlock}
  </main>
</body>
</html>`;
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

  app.get('/.well-known/assetlinks.json', async (_request, reply) => {
    reply.header('Cache-Control', 'public, max-age=3600');
    const packageName = options.androidAppPackageName?.trim();
    const fingerprints = (options.androidAppSha256CertFingerprints ?? [])
      .map((fp) => fp.trim())
      .filter((fp) => fp.length > 0);

    if (!packageName || fingerprints.length === 0) {
      return reply.code(200).type('application/json; charset=utf-8').send([]);
    }

    return reply
      .code(200)
      .type('application/json; charset=utf-8')
      .send([
        {
          relation: ['delegate_permission/common.handle_all_urls'],
          target: {
            namespace: 'android_app',
            package_name: packageName,
            sha256_cert_fingerprints: fingerprints
          }
        }
      ]);
  });

  const inviteHtml = renderInviteFallbackHtml(
    options.appPublicName ?? 'Lunara',
    options.inviteFallbackDownloadUrl
  );

  const sendInviteFallback = async (_request: unknown, reply: import('fastify').FastifyReply) => {
    reply.header('Cache-Control', 'no-store');
    reply.header('Referrer-Policy', 'no-referrer');
    reply.header('X-Content-Type-Options', 'nosniff');
    return reply.code(200).type('text/html; charset=utf-8').send(inviteHtml);
  };

  app.get('/invite', sendInviteFallback);
  app.get('/invite/*', sendInviteFallback);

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
