import { generateKeyPair, SignJWT, type CryptoKey } from 'jose';
import type { FastifyInstance } from 'fastify';
import { buildApp } from '../../src/app.js';
import { createSupabaseJwtVerifier } from '../../src/auth/jwt.js';
import { InMemoryTrackerRepository } from '../../src/db/memory-repository.js';
import { InMemoryAuthAdminClient } from '../../src/services/auth-admin.js';
import { InMemoryStorageClient } from '../../src/services/storage.js';

export const TEST_ISSUER = 'https://test-project.supabase.co/auth/v1';
export const TEST_AUDIENCE = 'authenticated';

export interface TestContext {
  app: FastifyInstance;
  repository: InMemoryTrackerRepository;
  storage: InMemoryStorageClient;
  authAdmin: InMemoryAuthAdminClient;
  privateKey: CryptoKey;
  publicKey: CryptoKey;
  now: Date;
  setNow(date: Date): void;
  mintToken(options: {
    sub: string;
    issuer?: string;
    audience?: string;
    iat?: number;
    authTime?: number;
    exp?: number;
    privateKey?: CryptoKey;
    alg?: string;
  }): Promise<string>;
}

export async function createTestContext(overrides?: {
  now?: Date;
  rateLimitShareCreateMax?: number;
  rateLimitShareRedeemMax?: number;
  loggerStream?: NodeJS.WritableStream;
  logLevel?: 'fatal' | 'error' | 'warn' | 'info' | 'debug' | 'trace' | 'silent';
}): Promise<TestContext> {
  const { privateKey, publicKey } = await generateKeyPair('ES256');
  const repository = new InMemoryTrackerRepository();
  const storage = new InMemoryStorageClient('tracker-exports');
  const authAdmin = new InMemoryAuthAdminClient();

  let currentNow = overrides?.now ?? new Date('2026-06-15T12:00:00.000Z');

  const tokenVerifier = createSupabaseJwtVerifier({
    issuer: TEST_ISSUER,
    audience: TEST_AUDIENCE,
    keyResolver: publicKey,
    now: () => currentNow
  });

  const appOptions: Parameters<typeof buildApp>[0] = {
    repository,
    tokenVerifier,
    storage,
    authAdmin,
    logLevel: overrides?.logLevel ?? 'silent',
    rateLimitShareCreateMax: overrides?.rateLimitShareCreateMax ?? 10,
    rateLimitShareRedeemMax: overrides?.rateLimitShareRedeemMax ?? 15,
    now: () => currentNow
  };
  if (overrides?.loggerStream) {
    appOptions.loggerStream = overrides.loggerStream;
  }

  const app = await buildApp(appOptions);

  async function mintToken(opts: {
    sub: string;
    issuer?: string;
    audience?: string;
    iat?: number;
    authTime?: number;
    exp?: number;
    privateKey?: CryptoKey;
    alg?: string;
  }): Promise<string> {
    const nowSec = Math.floor(currentNow.getTime() / 1000);
    const iat = opts.iat ?? nowSec;
    const exp = opts.exp ?? nowSec + 3600;

    const payload: Record<string, unknown> = {};
    if (opts.authTime !== undefined) {
      payload['auth_time'] = opts.authTime;
    }

    return new SignJWT(payload)
      .setProtectedHeader({ alg: opts.alg ?? 'ES256' })
      .setIssuer(opts.issuer ?? TEST_ISSUER)
      .setAudience(opts.audience ?? TEST_AUDIENCE)
      .setSubject(opts.sub)
      .setIssuedAt(iat)
      .setExpirationTime(exp)
      .sign(opts.privateKey ?? privateKey);
  }

  return {
    app,
    repository,
    storage,
    authAdmin,
    privateKey,
    publicKey,
    get now() {
      return currentNow;
    },
    setNow(date: Date) {
      currentNow = date;
    },
    mintToken
  };
}
