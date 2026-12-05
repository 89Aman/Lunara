import { createRemoteJWKSet, jwtVerify, type CryptoKey, type JWTVerifyGetKey, type KeyObject } from 'jose';
import { z } from 'zod';

const UUID_SCHEMA = z.string().uuid();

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
  issuedAt: number;
  authTime: number;
  expiresAt: number;
}

export interface JwtVerifierOptions {
  issuer: string;
  audience: string;
  jwksUrl?: string;
  keyResolver?: JWTVerifyGetKey | CryptoKey | KeyObject;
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
    (options.jwksUrl ? createRemoteJWKSet(new URL(options.jwksUrl)) : undefined);

  if (!keyResolver) {
    throw new Error('Either jwksUrl or keyResolver must be provided to createSupabaseJwtVerifier');
  }
  const resolvedKey = keyResolver;

  const clockTolerance = options.clockToleranceSeconds ?? 5;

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

      if (typeof payload.exp !== 'number' || typeof payload.iat !== 'number') {
        throw new AuthError('INVALID_CLAIMS', 'Token must include exp and iat claims');
      }

      const rawAuthTime = payload['auth_time'];
      const authTime =
        typeof rawAuthTime === 'number' && Number.isFinite(rawAuthTime)
          ? rawAuthTime
          : payload.iat;

      return {
        userId: subResult.data,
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
  const nowSeconds = Math.floor(nowMs / 1000);
  const ageSeconds = nowSeconds - user.authTime;
  return ageSeconds >= -60 && ageSeconds <= maxAgeSeconds;
}
