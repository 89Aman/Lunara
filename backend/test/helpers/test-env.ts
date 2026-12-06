import { generateKeyPair, SignJWT, type CryptoKey } from 'jose';
import type { FastifyInstance } from 'fastify';
import { buildApp } from '../../src/app.js';
import { createSupabaseJwtVerifier } from '../../src/auth/jwt.js';
import { InMemoryTrackerRepository } from '../../src/db/memory-repository.js';
import { InMemoryAuthAdminClient } from '../../src/services/auth-admin.js';
import type { HoroscopeService } from '../../src/services/horoscope.js';
import { InMemoryStorageClient } from '../../src/services/storage.js';

export const TEST_ISSUER = 'https://test-project.supabase.co/auth/v1';
export const TEST_AUDIENCE = 'authenticated';

export interface MintTokenOptions {
  sub: string;
  issuer?: string;
  audience?: string;
  role?: string | null;
  email?: string | null;
  isAnonymous?: boolean;
  emailVerified?: boolean | null;
  includeMetadataEmailVerified?: boolean;
  iat?: number;
  authTime?: number | null;
  amr?: Array<{ method: string; timestamp: number }> | null;
  exp?: number;
  privateKey?: CryptoKey;
  alg?: string;
}

export interface TestContext {
  app: FastifyInstance;
  repository: InMemoryTrackerRepository;
  storage: InMemoryStorageClient;
  authAdmin: InMemoryAuthAdminClient;
  privateKey: CryptoKey;
  publicKey: CryptoKey;
  now: Date;
  setNow(date: Date): void;
  mintToken(options: MintTokenOptions): Promise<string>;
}

export async function createTestContext(overrides?: {
  now?: Date;
  rateLimitShareCreateMax?: number;
  rateLimitShareRedeemMax?: number;
  loggerStream?: NodeJS.WritableStream;
  logLevel?: 'fatal' | 'error' | 'warn' | 'info' | 'debug' | 'trace' | 'silent';
  requireEmailVerified?: boolean;
  androidAppPackageName?: string;
  androidAppSha256CertFingerprints?: string[];
  inviteFallbackDownloadUrl?: string;
  appPublicName?: string;
  horoscopeService?: HoroscopeService;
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
    requireEmailVerified: overrides?.requireEmailVerified ?? true,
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
    androidAppPackageName: overrides?.androidAppPackageName,
    androidAppSha256CertFingerprints: overrides?.androidAppSha256CertFingerprints ?? [],
    inviteFallbackDownloadUrl: overrides?.inviteFallbackDownloadUrl,
    appPublicName: overrides?.appPublicName ?? 'Stardust',
    ...(overrides?.horoscopeService ? { horoscopeService: overrides.horoscopeService } : {}),
    now: () => currentNow
  };
  if (overrides?.loggerStream) {
    appOptions.loggerStream = overrides.loggerStream;
  }

  const app = await buildApp(appOptions);

  async function mintToken(opts: MintTokenOptions): Promise<string> {
    const nowSec = Math.floor(currentNow.getTime() / 1000);
    const iat = opts.iat ?? nowSec;
    const exp = opts.exp ?? nowSec + 3600;

    const payload: Record<string, unknown> = {};

    if (opts.role !== null) {
      payload['role'] = opts.role ?? 'authenticated';
    }

    if (opts.email !== null) {
      payload['email'] = opts.email ?? `user-${opts.sub.slice(0, 8)}@example.com`;
    }

    payload['is_anonymous'] = opts.isAnonymous ?? false;

    if (opts.emailVerified !== undefined) {
      if (opts.emailVerified !== null) {
        payload['email_verified'] = opts.emailVerified;
      }
    } else if (opts.amr === null) {
      payload['email_verified'] = true;
    }

    if (opts.authTime !== undefined && opts.authTime !== null) {
      payload['auth_time'] = opts.authTime;
    }

    if (opts.amr !== undefined) {
      if (opts.amr !== null) {
        payload['amr'] = opts.amr;
      }
    } else if (opts.authTime === undefined) {
      payload['amr'] = [{ method: 'otp', timestamp: iat }];
    } else if (opts.emailVerified === undefined) {
      payload['email_verified'] = true;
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
