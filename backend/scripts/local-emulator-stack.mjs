import crypto from 'node:crypto';
import http from 'node:http';
import { exportJWK, generateKeyPair, SignJWT } from 'jose';
import { buildApp } from '../dist/app.js';
import { createSupabaseJwtVerifier } from '../dist/auth/jwt.js';
import { InMemoryTrackerRepository } from '../dist/db/memory-repository.js';
import { InMemoryAuthAdminClient } from '../dist/services/auth-admin.js';
import { InMemoryStorageClient } from '../dist/services/storage.js';

const AUTH_HOST = '127.0.0.1';
const AUTH_PORT = 8081;
const AUTH_ISSUER = `http://${AUTH_HOST}:${AUTH_PORT}/auth/v1`;
const JWKS_URL = `${AUTH_ISSUER}/.well-known/jwks.json`;
const BACKEND_HOST = '0.0.0.0';
const BACKEND_PORT = 8080;
const KEY_ID = 'local-emulator-es256';
const TEST_OTP_CODE = '123456';

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(body)
  });
  res.end(body);
}

async function readJsonBody(req) {
  const chunks = [];
  for await (const chunk of req) {
    chunks.push(chunk);
  }
  const raw = Buffer.concat(chunks).toString('utf8').trim();
  if (!raw) {
    return {};
  }
  return JSON.parse(raw);
}

async function main() {
  const { privateKey, publicKey } = await generateKeyPair('ES256');
  const publicJwk = await exportJWK(publicKey);
  publicJwk.kid = KEY_ID;
  publicJwk.use = 'sig';
  publicJwk.alg = 'ES256';

  const usersByEmail = new Map();
  const refreshTokens = new Map();

  function getOrCreateUser(email) {
    const normalized = email.trim().toLowerCase();
    let user = usersByEmail.get(normalized);
    if (!user) {
      user = {
        id: crypto.randomUUID(),
        email: normalized
      };
      usersByEmail.set(normalized, user);
    }
    return user;
  }

  async function issueSession(user, authTimestamp) {
    const nowSec = Math.floor(Date.now() / 1000);
    const otpTs = authTimestamp ?? nowSec;
    const expiresIn = 3600;

    const accessToken = await new SignJWT({
      role: 'authenticated',
      email: user.email,
      email_verified: true,
      is_anonymous: false,
      amr: [{ method: 'otp', timestamp: otpTs }]
    })
      .setProtectedHeader({ alg: 'ES256', kid: KEY_ID })
      .setIssuer(AUTH_ISSUER)
      .setAudience('authenticated')
      .setSubject(user.id)
      .setIssuedAt(nowSec)
      .setExpirationTime(nowSec + expiresIn)
      .sign(privateKey);

    const refreshToken = crypto.randomBytes(32).toString('hex');
    refreshTokens.set(refreshToken, { user, otpTs });

    return {
      access_token: accessToken,
      token_type: 'bearer',
      expires_in: expiresIn,
      expires_at: nowSec + expiresIn,
      refresh_token: refreshToken,
      user: {
        id: user.id,
        aud: 'authenticated',
        role: 'authenticated',
        email: user.email,
        email_confirmed_at: new Date(otpTs * 1000).toISOString()
      }
    };
  }

  const authServer = http.createServer(async (req, res) => {
    const url = new URL(req.url ?? '/', `http://${AUTH_HOST}:${AUTH_PORT}`);
    const method = req.method ?? 'GET';

    try {
      if (method === 'GET' && url.pathname === '/auth/v1/.well-known/jwks.json') {
        return sendJson(res, 200, { keys: [publicJwk] });
      }

      if (method === 'GET' && url.pathname === '/auth/v1/health') {
        return sendJson(res, 200, { status: 'ok' });
      }

      if (method === 'POST' && url.pathname === '/auth/v1/otp') {
        const body = await readJsonBody(req);
        if (typeof body.email !== 'string' || !body.email.includes('@')) {
          return sendJson(res, 400, {
            error: 'invalid_request',
            error_description: 'Valid email is required'
          });
        }
        getOrCreateUser(body.email);
        return sendJson(res, 200, {});
      }

      if (method === 'POST' && url.pathname === '/auth/v1/verify') {
        const body = await readJsonBody(req);
        if (typeof body.email !== 'string' || !body.email.includes('@')) {
          return sendJson(res, 400, {
            error: 'invalid_request',
            error_description: 'Valid email is required'
          });
        }
        if (body.token !== TEST_OTP_CODE) {
          return sendJson(res, 400, {
            error: 'invalid_grant',
            error_description: 'Invalid OTP code'
          });
        }
        const user = getOrCreateUser(body.email);
        const session = await issueSession(user);
        return sendJson(res, 200, session);
      }

      if (method === 'POST' && url.pathname === '/auth/v1/token') {
        const body = await readJsonBody(req);
        const grantType = url.searchParams.get('grant_type') ?? body.grant_type;
        if (grantType !== 'refresh_token' || typeof body.refresh_token !== 'string') {
          return sendJson(res, 400, {
            error: 'unsupported_grant_type',
            error_description: 'Only grant_type=refresh_token is supported'
          });
        }
        const entry = refreshTokens.get(body.refresh_token);
        if (!entry) {
          return sendJson(res, 400, {
            error: 'invalid_grant',
            error_description: 'Invalid refresh token'
          });
        }
        refreshTokens.delete(body.refresh_token);
        const session = await issueSession(entry.user, entry.otpTs);
        return sendJson(res, 200, session);
      }

      if (method === 'POST' && url.pathname === '/auth/v1/logout') {
        const body = await readJsonBody(req).catch(() => ({}));
        if (typeof body.refresh_token === 'string') {
          refreshTokens.delete(body.refresh_token);
        }
        res.writeHead(204);
        res.end();
        return;
      }

      return sendJson(res, 404, { error: 'not_found', error_description: 'Route not found' });
    } catch (error) {
      return sendJson(res, 400, {
        error: 'invalid_request',
        error_description: error instanceof Error ? error.message : 'Malformed request'
      });
    }
  });

  await new Promise((resolve, reject) => {
    authServer.once('error', reject);
    authServer.listen(AUTH_PORT, AUTH_HOST, () => {
      authServer.removeListener('error', reject);
      resolve();
    });
  });

  const repository = new InMemoryTrackerRepository();
  const storage = new InMemoryStorageClient('tracker-exports');
  const authAdmin = new InMemoryAuthAdminClient();
  const tokenVerifier = createSupabaseJwtVerifier({
    issuer: AUTH_ISSUER,
    audience: 'authenticated',
    jwksUrl: JWKS_URL,
    requireEmailVerified: true
  });

  const app = await buildApp({
    repository,
    tokenVerifier,
    storage,
    authAdmin,
    logLevel: 'info',
    appPublicName: 'Lunara'
  });

  await app.listen({ host: BACKEND_HOST, port: BACKEND_PORT });

  console.log(`Mock Supabase Auth listening on http://${AUTH_HOST}:${AUTH_PORT}/auth/v1`);
  console.log(`Lunara backend listening on http://${BACKEND_HOST}:${BACKEND_PORT}`);

  const shutdown = async () => {
    await app.close();
    await new Promise((resolve) => authServer.close(resolve));
    process.exit(0);
  };

  process.on('SIGINT', () => {
    void shutdown();
  });
  process.on('SIGTERM', () => {
    void shutdown();
  });
}

main().catch((error) => {
  console.error('Failed to start local emulator stack:', error);
  process.exit(1);
});
