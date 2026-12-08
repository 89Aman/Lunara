import Fastify, { type FastifyInstance } from 'fastify';
import { ProviderManager } from './ai/provider-manager.js';
import { ChatSessionStore } from './ai/session-store.js';
import type { TokenVerifier } from './auth/jwt.js';
import type { TrackerRepository } from './db/repository.js';
import { createLoggerOptions } from './logger.js';
import { createSlidingWindowRateLimiter, type RateLimiter } from './middleware/rate-limit.js';
import { registerV1Routes } from './routes/v1.js';
import type { AuthAdminClient } from './services/auth-admin.js';
import { createHoroscopeService, type HoroscopeService } from './services/horoscope.js';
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
  rateLimitChatMax?: number;
  rateLimitChatWindowMs?: number;
  androidAppPackageName?: string | undefined;
  androidAppSha256CertFingerprints?: string[];
  inviteFallbackDownloadUrl?: string | undefined;
  appPublicName?: string;
  horoscopeService?: HoroscopeService;
  aiProviderManager?: ProviderManager;
  chatSessionStore?: ChatSessionStore;
  chatLimiter?: RateLimiter;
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
    body { font-family: system-ui, -apple-system, sans-serif; margin: 0; padding: 2rem; background: linear-gradient(180deg, #14153d 0%, #1f225a 55%, #333880 100%); min-height: 100vh; color: #181933; display: flex; align-items: center; justify-content: center; box-sizing: border-box; }
    main { max-width: 28rem; width: 100%; padding: 2rem; background: #faf8f6; border: 1px solid #e1dff0; border-radius: 24px; box-shadow: 0 18px 40px rgba(20, 21, 61, 0.28); }
    .brand { display: inline-flex; align-items: center; gap: 0.6rem; margin-bottom: 1rem; color: #14153d; font-weight: 700; letter-spacing: 0.14em; font-size: 0.85rem; text-transform: uppercase; }
    .moon { width: 14px; height: 14px; border-radius: 50%; background: #f5e6c8; box-shadow: 0 0 0 3px #14153d; display: inline-block; }
    h1 { margin: 0 0 0.75rem; font-size: 1.4rem; color: #14153d; }
    p { line-height: 1.55; color: #5a5d7a; margin: 0 0 1rem; }
    .cta { display: inline-block; margin-top: 0.5rem; padding: 0.75rem 1.35rem; border-radius: 999px; background: #1f225a; color: #ffffff; text-decoration: none; font-weight: 600; }
  </style>
</head>
<body>
  <main>
    <div class="brand"><span class="moon" aria-hidden="true"></span><span>${safeName}</span></div>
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

  // Tolerate empty bodies on DELETE/bodyless requests from Android HttpURLConnection
  // (which may omit Content-Type or default to application/x-www-form-urlencoded).
  app.removeContentTypeParser('application/json');
  app.addContentTypeParser(
    'application/json',
    { parseAs: 'string' },
    (_request, body, done) => {
      const raw = typeof body === 'string' ? body.trim() : '';
      if (raw.length === 0) {
        done(null, undefined);
        return;
      }
      try {
        done(null, JSON.parse(raw));
      } catch (err) {
        const parseErr = err as Error & { statusCode?: number; code?: string };
        parseErr.statusCode = 400;
        parseErr.code = 'INVALID_JSON';
        done(parseErr, undefined);
      }
    }
  );
  app.addContentTypeParser(
    'application/x-www-form-urlencoded',
    { parseAs: 'string' },
    (_request, body, done) => {
      const raw = typeof body === 'string' ? body.trim() : '';
      done(null, raw.length === 0 ? undefined : raw);
    }
  );

  app.setErrorHandler((err, request, reply) => {
    const fastifyErr = err as Error & { statusCode?: number; code?: string };
    const statusCode =
      typeof fastifyErr.statusCode === 'number' && fastifyErr.statusCode >= 400
        ? fastifyErr.statusCode
        : 500;
    const code = fastifyErr.code ?? (statusCode >= 500 ? 'INTERNAL_ERROR' : 'REQUEST_ERROR');
    const route = request.routeOptions?.url ?? request.url.split('?')[0];
    const logPayload = {
      event: 'http_error',
      method: request.method,
      route,
      statusCode,
      errCode: code,
      ...(statusCode >= 500 || statusCode === 415
        ? {
            '@type': 'type.googleapis.com/google.devtools.clouderrorreporting.v1beta1.ReportedErrorEvent',
            message: `${request.method} ${route} failed with ${statusCode} (${code})`
          }
        : {})
    };
    if (statusCode >= 500) {
      request.log.error(logPayload, 'Unhandled server error');
    } else {
      request.log.warn(logPayload, 'Handled request error');
    }
    const message =
      statusCode >= 500
        ? 'Something went wrong. Please try again.'
        : fastifyErr.message || 'Could not complete that request.';
    return reply.code(statusCode).send({ error: { code, message } });
  });

  app.addHook('onResponse', async (request, reply) => {
    const status = reply.statusCode;
    if (status >= 500 || status === 400 || status === 405 || status === 415 || status === 422) {
      const route = request.routeOptions?.url ?? request.url.split('?')[0];
      request.log.warn(
        {
          event: 'api_error_response',
          method: request.method,
          route,
          statusCode: status
        },
        'Tracked error response'
      );
    }
  });

  app.get('/healthz', async (_request, reply) => {
    reply.header('Cache-Control', 'no-store');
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

  const horoscopeService =
    options.horoscopeService ?? createHoroscopeService({ now: nowDateFn });

  const chatLimiter =
    options.chatLimiter ??
    createSlidingWindowRateLimiter({
      maxRequests: options.rateLimitChatMax ?? 20,
      windowMs: options.rateLimitChatWindowMs ?? 60_000,
      now: nowMsFn
    });

  const aiProviderManager =
    options.aiProviderManager ?? new ProviderManager({ providers: [], now: nowDateFn });

  const chatSessionStore =
    options.chatSessionStore ?? new ChatSessionStore({ now: nowDateFn });

  const registerRoutesAtPrefix = async (prefix: string) => {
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
          horoscopeService,
          aiProviderManager,
          chatSessionStore,
          chatLimiter,
          now: nowDateFn
        });
      },
      { prefix }
    );
  };

  await registerRoutesAtPrefix('/v1');
  await registerRoutesAtPrefix('/api/v1');

  return app;
}
