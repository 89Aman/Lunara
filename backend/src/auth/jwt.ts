import { createRemoteJWKSet, jwtVerify, type CryptoKey, type JWTVerifyGetKey, type KeyObject } from 'jose';
import { z } from 'zod';

const UUID_SCHEMA = z.string().uuid();
const EMAIL_SCHEMA = z.string().trim().email();

const ALLOWED_ASYMMETRIC_ALGS = [
  'ES256',
  'ES384',
  'ES512',
  'RS256',
  'RS384',
  'RS512',
  'PS256',
  'EdDSA'
];

export interface AuthUser {
  userId: string;
  email: string;
  issuedAt: number;
  authTime: number | null;
  expiresAt: number;
}

export interface JwtVerifierOptions {
  issuer: string;
  audience: string;
  jwksUrl?: string;
  keyResolver?: JWTVerifyGetKey | CryptoKey | KeyObject;
  requireEmailVerified?: boolean;
  clockToleranceSeconds?: number;
  now?: () => Date;
}

export class AuthError extends Error {
  public readonly statusCode = 401;
  public readonly code: string;

  constructor(code: string, message: string) {
    super(message);
    this.name = 'AuthError';
    this.code = code;
  }
}

export interface TokenVerifier {
  verifyBearerHeader(authorizationHeader: string | undefined): Promise<AuthUser>;
  verifyToken(token: string): Promise<AuthUser>;
}

export function createSupabaseJwtVerifier(options: JwtVerifierOptions): TokenVerifier {
  const keyResolver =
    options.keyResolver ??
    (options.jwksUrl
      ? createRemoteJWKSet(new URL(options.jwksUrl), {
          cacheMaxAge: 600_000,
          cooldownDuration: 30_000
        })
      : undefined);

  if (!keyResolver) {
    throw new Error('Either jwksUrl or keyResolver must be provided to createSupabaseJwtVerifier');
  }
  const resolvedKey = keyResolver;

  const clockTolerance = options.clockToleranceSeconds ?? 5;
  const requireEmailVerified = options.requireEmailVerified ?? true;

  function isGoogleProvider(payload: Record<string, unknown>): boolean {
    const appMetadata = payload['app_metadata'];
    if (typeof appMetadata !== 'object' || appMetadata === null) {
      return false;
    }
    const meta = appMetadata as Record<string, unknown>;
    if (meta['provider'] === 'google') {
      return true;
    }
    const providers = meta['providers'];
    return Array.isArray(providers) && providers.includes('google');
  }

  function extractLatestTrustedAmrTimestamp(payload: Record<string, unknown>): number | null {
    const rawAmr = payload['amr'];
    if (!Array.isArray(rawAmr)) {
      return null;
    }

    const googleProvider = isGoogleProvider(payload);
    let latestTrustedTimestamp: number | null = null;
    for (const entry of rawAmr) {
      if (typeof entry !== 'object' || entry === null) {
        continue;
      }
      const record = entry as Record<string, unknown>;
      const method = record['method'];
      const isTrustedMethod =
        method === 'otp' ||
        method === 'magiclink' ||
        (method === 'oauth' && googleProvider);
      if (!isTrustedMethod) {
        continue;
      }
      const ts = record['timestamp'];
      if (typeof ts === 'number' && Number.isFinite(ts) && ts > 0) {
        const floored = Math.floor(ts);
        if (latestTrustedTimestamp === null || floored > latestTrustedTimestamp) {
          latestTrustedTimestamp = floored;
        }
      }
    }

    return latestTrustedTimestamp;
  }

  function extractAuthTime(
    payload: Record<string, unknown>,
    trustedAmrTimestamp: number | null
  ): number | null {
    const rawAuthTime = payload['auth_time'];
    if (typeof rawAuthTime === 'number' && Number.isFinite(rawAuthTime) && rawAuthTime > 0) {
      return Math.floor(rawAuthTime);
    }

    return trustedAmrTimestamp;
  }

  async function verifyToken(token: string): Promise<AuthUser> {
    if (!token || token.length > 8192) {
      throw new AuthError('INVALID_TOKEN', 'Missing or malformed bearer token');
    }

    try {
      const currentDate = options.now ? options.now() : new Date();
      const verifyOptions = {
        issuer: options.issuer,
        audience: options.audience,
        algorithms: ALLOWED_ASYMMETRIC_ALGS,
        clockTolerance,
        currentDate
      };

      const { payload } =
        typeof resolvedKey === 'function'
          ? await jwtVerify(token, resolvedKey, verifyOptions)
          : await jwtVerify(token, resolvedKey, verifyOptions);

      const subResult = UUID_SCHEMA.safeParse(payload.sub);
      if (!subResult.success) {
        throw new AuthError('INVALID_SUBJECT', 'Token subject must be a valid UUID');
      }

      if (
        typeof payload.exp !== 'number' ||
        !Number.isFinite(payload.exp) ||
        typeof payload.iat !== 'number' ||
        !Number.isFinite(payload.iat)
      ) {
        throw new AuthError('INVALID_CLAIMS', 'Token must include exp and iat claims');
      }

      const claims = payload as Record<string, unknown>;

      if (claims['role'] !== 'authenticated') {
        throw new AuthError('INVALID_ROLE', 'Authenticated user role is required');
      }

      if (claims['is_anonymous'] === true || claims['is_anonymous'] === 'true') {
        throw new AuthError('ANONYMOUS_NOT_ALLOWED', 'Anonymous sessions are not permitted');
      }

      const emailResult = EMAIL_SCHEMA.safeParse(claims['email']);
      if (!emailResult.success) {
        throw new AuthError('EMAIL_REQUIRED', 'Verified email identity is required');
      }

      const topLevelEmailVerified = claims['email_verified'];
      const emailConfirmedAt = claims['email_confirmed_at'];

      if (
        topLevelEmailVerified === false ||
        topLevelEmailVerified === 'false' ||
        emailConfirmedAt === null ||
        (typeof emailConfirmedAt === 'string' && emailConfirmedAt.trim().length === 0)
      ) {
        throw new AuthError('EMAIL_NOT_VERIFIED', 'Verified email identity is required');
      }

      const trustedAmrTimestamp = extractLatestTrustedAmrTimestamp(claims);

      if (requireEmailVerified) {
        const hasTrustedTopLevelVerification =
          topLevelEmailVerified === true ||
          (typeof emailConfirmedAt === 'string' && emailConfirmedAt.trim().length > 0);
        const hasTrustedAmr = trustedAmrTimestamp !== null;

        if (!hasTrustedAmr && !hasTrustedTopLevelVerification) {
          throw new AuthError('EMAIL_NOT_VERIFIED', 'Verified email identity is required');
        }
      }

      const authTime = extractAuthTime(claims, trustedAmrTimestamp);

      return {
        userId: subResult.data,
        email: emailResult.data,
        issuedAt: payload.iat,
        authTime,
        expiresAt: payload.exp
      };
    } catch (error) {
      if (error instanceof AuthError) {
        throw error;
      }
      throw new AuthError('INVALID_TOKEN', 'Token verification failed');
    }
  }

  async function verifyBearerHeader(authorizationHeader: string | undefined): Promise<AuthUser> {
    if (!authorizationHeader) {
      throw new AuthError('MISSING_TOKEN', 'Authorization header is required');
    }

    const parts = authorizationHeader.trim().split(/\s+/);
    if (parts.length !== 2 || parts[0]?.toLowerCase() !== 'bearer' || !parts[1]) {
      throw new AuthError('INVALID_AUTH_HEADER', 'Authorization header must use Bearer scheme');
    }

    return verifyToken(parts[1]);
  }

  return {
    verifyBearerHeader,
    verifyToken
  };
}

export function isFreshAuth(
  user: AuthUser,
  maxAgeSeconds: number,
  nowMs: number = Date.now()
): boolean {
  if (
    user.authTime === null ||
    !Number.isFinite(user.authTime) ||
    !Number.isFinite(maxAgeSeconds) ||
    maxAgeSeconds < 0
  ) {
    return false;
  }
  const nowSeconds = Math.floor(nowMs / 1000);
  const ageSeconds = nowSeconds - user.authTime;
  return ageSeconds >= -60 && ageSeconds <= maxAgeSeconds;
}
