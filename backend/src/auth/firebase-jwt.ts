import type { Auth, DecodedIdToken } from 'firebase-admin/auth';
import { z } from 'zod';
import { AuthError, type AuthUser, type TokenVerifier } from './jwt.js';

const FIREBASE_UID_REGEX = /^[A-Za-z0-9:_-]{1,128}$/;
const EMAIL_SCHEMA = z.string().trim().email();

export type FirebaseIdTokenVerifierFn = (
  idToken: string,
  checkRevoked?: boolean
) => Promise<DecodedIdToken>;

export interface FirebaseTokenVerifierOptions {
  auth?: Auth;
  verifyIdToken?: FirebaseIdTokenVerifierFn;
  requireEmailVerified?: boolean;
  checkRevoked?: boolean;
}

/**
 * Creates a TokenVerifier backed by Firebase Admin Auth ID token verification.
 */
export function createFirebaseTokenVerifier(
  options: FirebaseTokenVerifierOptions
): TokenVerifier {
  const verifyFn: FirebaseIdTokenVerifierFn | undefined =
    options.verifyIdToken ??
    (options.auth ? (token, checkRevoked) => options.auth!.verifyIdToken(token, checkRevoked) : undefined);

  if (!verifyFn) {
    throw new Error('Either auth or verifyIdToken must be provided to createFirebaseTokenVerifier');
  }

  const requireEmailVerified = options.requireEmailVerified ?? true;
  const checkRevoked = options.checkRevoked ?? true;

  async function verifyToken(token: string): Promise<AuthUser> {
    if (!token || token.length > 8192) {
      throw new AuthError('INVALID_TOKEN', 'Missing or malformed bearer token');
    }

    try {
      const decoded = await verifyFn!(token, checkRevoked);

      if (!decoded.uid || !FIREBASE_UID_REGEX.test(decoded.uid)) {
        throw new AuthError('INVALID_SUBJECT', 'Token subject must be a valid Firebase UID');
      }

      if (decoded.firebase?.sign_in_provider === 'anonymous') {
        throw new AuthError('ANONYMOUS_NOT_ALLOWED', 'Anonymous sessions are not permitted');
      }

      const emailResult = EMAIL_SCHEMA.safeParse(decoded.email);
      if (!emailResult.success) {
        throw new AuthError('EMAIL_REQUIRED', 'Verified email identity is required');
      }

      if (requireEmailVerified && decoded.email_verified !== true) {
        throw new AuthError('EMAIL_NOT_VERIFIED', 'Verified email identity is required');
      }

      const authTime =
        typeof decoded.auth_time === 'number' && Number.isFinite(decoded.auth_time) && decoded.auth_time > 0
          ? Math.floor(decoded.auth_time)
          : null;

      return {
        userId: decoded.uid,
        email: emailResult.data,
        issuedAt: decoded.iat,
        authTime,
        expiresAt: decoded.exp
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
