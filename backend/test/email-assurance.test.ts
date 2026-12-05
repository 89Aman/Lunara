import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { describe, it } from 'node:test';
import { generateKeyPair, SignJWT, type CryptoKey } from 'jose';
import { AuthError, createSupabaseJwtVerifier, isFreshAuth } from '../src/auth/jwt.js';

const ISSUER = 'https://test-project.supabase.co/auth/v1';
const AUDIENCE = 'authenticated';
const NOW = new Date('2026-06-15T12:00:00.000Z');
const NOW_SEC = Math.floor(NOW.getTime() / 1000);

async function mintJwt(
  privateKey: CryptoKey,
  claims: Record<string, unknown>,
  options?: {
    sub?: string;
    iat?: number;
    exp?: number;
  }
): Promise<string> {
  const iat = options?.iat ?? NOW_SEC;
  const exp = options?.exp ?? NOW_SEC + 3600;
  return new SignJWT(claims)
    .setProtectedHeader({ alg: 'ES256' })
    .setIssuer(ISSUER)
    .setAudience(AUDIENCE)
    .setSubject(options?.sub ?? randomUUID())
    .setIssuedAt(iat)
    .setExpirationTime(exp)
    .sign(privateKey);
}

describe('Email OTP assurance and DELETE freshness', () => {
  it('accepts standard Supabase email OTP tokens with trusted OTP AMR and nonempty email', async () => {
    const { privateKey, publicKey } = await generateKeyPair('ES256');
    const verifier = createSupabaseJwtVerifier({
      issuer: ISSUER,
      audience: AUDIENCE,
      keyResolver: publicKey,
      requireEmailVerified: true,
      now: () => NOW
    });

    const userId = randomUUID();
    const otpTimestamp = NOW_SEC - 20;
    const token = await mintJwt(
      privateKey,
      {
        role: 'authenticated',
        email: 'member@example.com',
        is_anonymous: false,
        amr: [{ method: 'otp', timestamp: otpTimestamp }]
      },
      { sub: userId }
    );

    const user = await verifier.verifyToken(token);
    assert.equal(user.userId, userId);
    assert.equal(user.email, 'member@example.com');
    assert.equal(user.authTime, otpTimestamp);
    assert.equal(isFreshAuth(user, 300, NOW.getTime()), true);
  });

  it('ignores client-editable user_metadata and accepts valid OTP AMR even if user_metadata.email_verified is false', async () => {
    const { privateKey, publicKey } = await generateKeyPair('ES256');
    const verifier = createSupabaseJwtVerifier({
      issuer: ISSUER,
      audience: AUDIENCE,
      keyResolver: publicKey,
      requireEmailVerified: true,
      now: () => NOW
    });

    const token = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'member@example.com',
      is_anonymous: false,
      amr: [{ method: 'otp', timestamp: NOW_SEC - 10 }],
      user_metadata: { email_verified: false }
    });

    const user = await verifier.verifyToken(token);
    assert.equal(user.email, 'member@example.com');
  });

  it('accepts trusted top-level email_verified or email_confirmed_at claims', async () => {
    const { privateKey, publicKey } = await generateKeyPair('ES256');
    const verifier = createSupabaseJwtVerifier({
      issuer: ISSUER,
      audience: AUDIENCE,
      keyResolver: publicKey,
      requireEmailVerified: true,
      now: () => NOW
    });

    const verifiedBoolToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'top-level@example.com',
      is_anonymous: false,
      email_verified: true
    });
    const confirmedAtToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'confirmed@example.com',
      is_anonymous: false,
      email_confirmed_at: '2026-06-15T11:50:00.000Z'
    });

    const user1 = await verifier.verifyToken(verifiedBoolToken);
    const user2 = await verifier.verifyToken(confirmedAtToken);
    assert.equal(user1.email, 'top-level@example.com');
    assert.equal(user2.email, 'confirmed@example.com');
  });

  it('rejects forged user_metadata.email_verified when strict verified-email is enabled', async () => {
    const { privateKey, publicKey } = await generateKeyPair('ES256');
    const verifier = createSupabaseJwtVerifier({
      issuer: ISSUER,
      audience: AUDIENCE,
      keyResolver: publicKey,
      requireEmailVerified: true,
      now: () => NOW
    });

    const forgedNoAmr = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'attacker@example.com',
      is_anonymous: false,
      user_metadata: {
        email_verified: true,
        email_confirmed_at: '2026-06-15T11:50:00.000Z',
        amr: [{ method: 'otp', timestamp: NOW_SEC }]
      }
    });

    const forgedWithNonOtpAmr = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'attacker@example.com',
      is_anonymous: false,
      amr: [{ method: 'refresh_token', timestamp: NOW_SEC }],
      user_metadata: { email_verified: true }
    });

    const forgedWithMalformedOtpAmr = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'attacker@example.com',
      is_anonymous: false,
      amr: [{ method: 'otp', timestamp: 0 }],
      user_metadata: { email_verified: true }
    });

    for (const token of [forgedNoAmr, forgedWithNonOtpAmr, forgedWithMalformedOtpAmr]) {
      await assert.rejects(
        () => verifier.verifyToken(token),
        (err: unknown) => err instanceof AuthError && err.code === 'EMAIL_NOT_VERIFIED'
      );
    }
  });

  it('rejects anonymous sessions, missing emails, and explicitly unverified top-level claims', async () => {
    const { privateKey, publicKey } = await generateKeyPair('ES256');
    const strictVerifier = createSupabaseJwtVerifier({
      issuer: ISSUER,
      audience: AUDIENCE,
      keyResolver: publicKey,
      requireEmailVerified: true,
      now: () => NOW
    });
    const relaxedVerifier = createSupabaseJwtVerifier({
      issuer: ISSUER,
      audience: AUDIENCE,
      keyResolver: publicKey,
      requireEmailVerified: false,
      now: () => NOW
    });

    const anonBoolToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'anon@example.com',
      is_anonymous: true,
      email_verified: true,
      amr: [{ method: 'otp', timestamp: NOW_SEC }]
    });
    const anonStringToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'anon@example.com',
      is_anonymous: 'true',
      amr: [{ method: 'otp', timestamp: NOW_SEC }]
    });
    const emptyEmailToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: '   ',
      is_anonymous: false,
      amr: [{ method: 'otp', timestamp: NOW_SEC }]
    });
    const explicitFalseToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'unverified@example.com',
      is_anonymous: false,
      email_verified: false,
      amr: [{ method: 'otp', timestamp: NOW_SEC }]
    });
    const explicitFalseStringToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'unverified@example.com',
      is_anonymous: false,
      email_verified: 'false',
      amr: [{ method: 'otp', timestamp: NOW_SEC }]
    });
    const explicitNullConfirmedToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'unverified@example.com',
      is_anonymous: false,
      email_confirmed_at: null,
      amr: [{ method: 'otp', timestamp: NOW_SEC }]
    });

    for (const token of [anonBoolToken, anonStringToken]) {
      await assert.rejects(
        () => strictVerifier.verifyToken(token),
        (err: unknown) => err instanceof AuthError && err.code === 'ANONYMOUS_NOT_ALLOWED'
      );
    }

    await assert.rejects(
      () => strictVerifier.verifyToken(emptyEmailToken),
      (err: unknown) => err instanceof AuthError && err.code === 'EMAIL_REQUIRED'
    );

    for (const token of [explicitFalseToken, explicitFalseStringToken, explicitNullConfirmedToken]) {
      await assert.rejects(
        () => strictVerifier.verifyToken(token),
        (err: unknown) => err instanceof AuthError && err.code === 'EMAIL_NOT_VERIFIED'
      );
      await assert.rejects(
        () => relaxedVerifier.verifyToken(token),
        (err: unknown) => err instanceof AuthError && err.code === 'EMAIL_NOT_VERIFIED'
      );
    }
  });

  it('requires OTP AMR timestamp or signed auth_time for DELETE freshness and never trusts iat or refresh_token AMR', async () => {
    const { privateKey, publicKey } = await generateKeyPair('ES256');
    const verifier = createSupabaseJwtVerifier({
      issuer: ISSUER,
      audience: AUDIENCE,
      keyResolver: publicKey,
      requireEmailVerified: true,
      now: () => NOW
    });

    // Stale OTP challenge refreshed recently -> refresh_token and iat must NOT make DELETE fresh.
    const refreshedStaleOtpToken = await mintJwt(
      privateKey,
      {
        role: 'authenticated',
        email: 'member@example.com',
        is_anonymous: false,
        amr: [
          { method: 'otp', timestamp: NOW_SEC - 600 },
          { method: 'refresh_token', timestamp: NOW_SEC - 5 }
        ]
      },
      { iat: NOW_SEC - 5 }
    );
    const refreshedUser = await verifier.verifyToken(refreshedStaleOtpToken);
    assert.equal(refreshedUser.authTime, NOW_SEC - 600);
    assert.equal(isFreshAuth(refreshedUser, 300, NOW.getTime()), false);

    // Top-level verified email with fresh iat and refresh_token AMR only -> authTime must be null.
    const refreshOnlyToken = await mintJwt(
      privateKey,
      {
        role: 'authenticated',
        email: 'member@example.com',
        is_anonymous: false,
        email_verified: true,
        amr: [{ method: 'refresh_token', timestamp: NOW_SEC - 5 }]
      },
      { iat: NOW_SEC - 5 }
    );
    const refreshOnlyUser = await verifier.verifyToken(refreshOnlyToken);
    assert.equal(refreshOnlyUser.authTime, null);
    assert.equal(isFreshAuth(refreshOnlyUser, 300, NOW.getTime()), false);

    // Multiple OTP challenges -> uses latest OTP timestamp.
    const reVerifiedOtpToken = await mintJwt(
      privateKey,
      {
        role: 'authenticated',
        email: 'member@example.com',
        is_anonymous: false,
        amr: [
          { method: 'otp', timestamp: NOW_SEC - 900 },
          { method: 'otp', timestamp: NOW_SEC - 15 }
        ]
      },
      { iat: NOW_SEC - 15 }
    );
    const reVerifiedUser = await verifier.verifyToken(reVerifiedOtpToken);
    assert.equal(reVerifiedUser.authTime, NOW_SEC - 15);
    assert.equal(isFreshAuth(reVerifiedUser, 300, NOW.getTime()), true);

    // Signed auth_time is respected when fresh and rejected when stale.
    const freshAuthTimeToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'member@example.com',
      is_anonymous: false,
      email_verified: true,
      auth_time: NOW_SEC - 30
    });
    const staleAuthTimeToken = await mintJwt(
      privateKey,
      {
        role: 'authenticated',
        email: 'member@example.com',
        is_anonymous: false,
        email_verified: true,
        auth_time: NOW_SEC - 600
      },
      { iat: NOW_SEC - 5 }
    );
    const freshAuthTimeUser = await verifier.verifyToken(freshAuthTimeToken);
    const staleAuthTimeUser = await verifier.verifyToken(staleAuthTimeToken);
    assert.equal(isFreshAuth(freshAuthTimeUser, 300, NOW.getTime()), true);
    assert.equal(isFreshAuth(staleAuthTimeUser, 300, NOW.getTime()), false);
  });

  it('accepts Google OAuth and magiclink AMR claims and uses their timestamp for freshness', async () => {
    const { privateKey, publicKey } = await generateKeyPair('ES256');
    const verifier = createSupabaseJwtVerifier({
      issuer: ISSUER,
      audience: AUDIENCE,
      keyResolver: publicKey,
      requireEmailVerified: true,
      now: () => NOW
    });

    const googleToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'google-user@example.com',
      is_anonymous: false,
      app_metadata: { provider: 'google', providers: ['google'] },
      amr: [{ method: 'oauth', timestamp: NOW_SEC - 20 }]
    });
    const googleUser = await verifier.verifyToken(googleToken);
    assert.equal(googleUser.email, 'google-user@example.com');
    assert.equal(googleUser.authTime, NOW_SEC - 20);
    assert.equal(isFreshAuth(googleUser, 300, NOW.getTime()), true);

    const magicLinkToken = await mintJwt(privateKey, {
      role: 'authenticated',
      email: 'magic@example.com',
      is_anonymous: false,
      amr: [{ method: 'magiclink', timestamp: NOW_SEC - 40 }]
    });
    const magicUser = await verifier.verifyToken(magicLinkToken);
    assert.equal(magicUser.email, 'magic@example.com');
    assert.equal(magicUser.authTime, NOW_SEC - 40);
    assert.equal(isFreshAuth(magicUser, 300, NOW.getTime()), true);
  });
});
