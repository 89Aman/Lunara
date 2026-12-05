import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { describe, it } from 'node:test';
import { generateKeyPair, SignJWT } from 'jose';
import { createTestContext, TEST_AUDIENCE, TEST_ISSUER } from './helpers/test-env.js';

describe('JWT verification', () => {
  it('accepts a valid asymmetric Supabase JWT and derives acting user from sub', async () => {
    const ctx = await createTestContext();
    const userId = randomUUID();
    const token = await ctx.mintToken({ sub: userId });

    const res = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${token}` }
    });

    assert.equal(res.statusCode, 200);
    assert.deepEqual(res.json(), { periods: [] });
    await ctx.app.close();
  });

  it('returns 401 for missing authorization header', async () => {
    const ctx = await createTestContext();
    const res = await ctx.app.inject({ method: 'GET', url: '/v1/periods' });
    assert.equal(res.statusCode, 401);
    await ctx.app.close();
  });

  it('returns 401 for an expired token', async () => {
    const ctx = await createTestContext();
    const nowSec = Math.floor(ctx.now.getTime() / 1000);
    const expiredToken = await ctx.mintToken({
      sub: randomUUID(),
      iat: nowSec - 7200,
      exp: nowSec - 60
    });

    const res = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${expiredToken}` }
    });

    assert.equal(res.statusCode, 401);
    await ctx.app.close();
  });

  it('returns 401 for a token from another Supabase project (wrong issuer or signing key)', async () => {
    const ctx = await createTestContext();
    const otherKey = await generateKeyPair('ES256');

    const wrongIssuerToken = await ctx.mintToken({
      sub: randomUUID(),
      issuer: 'https://other-project.supabase.co/auth/v1'
    });
    const wrongKeyToken = await ctx.mintToken({
      sub: randomUUID(),
      privateKey: otherKey.privateKey
    });

    const res1 = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${wrongIssuerToken}` }
    });
    const res2 = await ctx.app.inject({
      method: 'GET',
      url: '/v1/periods',
      headers: { authorization: `Bearer ${wrongKeyToken}` }
    });

    assert.equal(res1.statusCode, 401);
    assert.equal(res2.statusCode, 401);
    await ctx.app.close();
  });

  it('returns 401 for wrong audience, non-UUID sub, or symmetric HS256 token', async () => {
    const ctx = await createTestContext();
    const nowSec = Math.floor(ctx.now.getTime() / 1000);

    const wrongAudToken = await ctx.mintToken({
      sub: randomUUID(),
      audience: 'anon'
    });

    const badSubToken = await ctx.mintToken({
      sub: 'not-a-uuid'
    });

    const hs256Token = await new SignJWT({})
      .setProtectedHeader({ alg: 'HS256' })
      .setIssuer(TEST_ISSUER)
      .setAudience(TEST_AUDIENCE)
      .setSubject(randomUUID())
      .setIssuedAt(nowSec)
      .setExpirationTime(nowSec + 3600)
      .sign(new TextEncoder().encode('super-secret-symmetric-key-32-bytes!'));

    for (const token of [wrongAudToken, badSubToken, hs256Token]) {
      const res = await ctx.app.inject({
        method: 'GET',
        url: '/v1/periods',
        headers: { authorization: `Bearer ${token}` }
      });
      assert.equal(res.statusCode, 401);
    }

    await ctx.app.close();
  });

  it('rejects signed anonymous Supabase JWTs, non-authenticated roles, and unverified/missing emails', async () => {
    const ctx = await createTestContext();

    const anonFlagToken = await ctx.mintToken({
      sub: randomUUID(),
      isAnonymous: true
    });
    const anonRoleToken = await ctx.mintToken({
      sub: randomUUID(),
      role: 'anon'
    });
    const missingEmailToken = await ctx.mintToken({
      sub: randomUUID(),
      email: null
    });
    const unverifiedEmailToken = await ctx.mintToken({
      sub: randomUUID(),
      emailVerified: false
    });
    const missingVerificationClaimToken = await ctx.mintToken({
      sub: randomUUID(),
      emailVerified: null,
      amr: null
    });

    for (const token of [
      anonFlagToken,
      anonRoleToken,
      missingEmailToken,
      unverifiedEmailToken,
      missingVerificationClaimToken
    ]) {
      const res = await ctx.app.inject({
        method: 'GET',
        url: '/v1/periods',
        headers: { authorization: `Bearer ${token}` }
      });
      assert.equal(res.statusCode, 401);
    }

    await ctx.app.close();
  });
});
