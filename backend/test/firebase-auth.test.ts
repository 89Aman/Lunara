import assert from 'node:assert/strict';
import test from 'node:test';
import type { DecodedIdToken } from 'firebase-admin/auth';
import { createFirebaseTokenVerifier } from '../src/auth/firebase-jwt.js';
import { AuthError, isFreshAuth } from '../src/auth/jwt.js';
import { loadConfig } from '../src/config.js';

function makeDecodedToken(overrides: Partial<DecodedIdToken> = {}): DecodedIdToken {
  const now = Math.floor(Date.now() / 1000);
  return {
    aud: 'personal-use-d8775',
    auth_time: now - 30,
    email: 'lunara@example.com',
    email_verified: true,
    exp: now + 3600,
    firebase: {
      identities: {
        email: ['lunara@example.com']
      },
      sign_in_provider: 'google.com'
    },
    iat: now,
    iss: 'https://securetoken.google.com/personal-use-d8775',
    sub: 'firebaseUid123456',
    uid: 'firebaseUid123456',
    ...overrides
  };
}

test('loadConfig defaults to firebase provider without DATABASE_URL or SUPABASE_URL', () => {
  const cfg = loadConfig({
    NODE_ENV: 'production'
  });

  assert.equal(cfg.backendProvider, 'firebase');
  assert.equal(cfg.firestoreCollectionPrefix, 'lunara_');
  assert.equal(cfg.firebaseStoragePrefix, 'lunara');
  assert.equal(cfg.databaseUrl, undefined);
  assert.equal(cfg.supabaseUrl, undefined);
});

test('loadConfig requires DATABASE_URL and SUPABASE_URL when BACKEND_PROVIDER=supabase', () => {
  assert.throws(() => {
    loadConfig({
      BACKEND_PROVIDER: 'supabase'
    });
  });
});

test('createFirebaseTokenVerifier accepts verified Firebase ID token with non-UUID UID', async () => {
  const verifier = createFirebaseTokenVerifier({
    verifyIdToken: async () => makeDecodedToken()
  });

  const user = await verifier.verifyBearerHeader('Bearer valid-firebase-id-token');
  assert.equal(user.userId, 'firebaseUid123456');
  assert.equal(user.email, 'lunara@example.com');
  assert.ok(isFreshAuth(user, 300));
});

test('createFirebaseTokenVerifier rejects anonymous Firebase sessions', async () => {
  const verifier = createFirebaseTokenVerifier({
    verifyIdToken: async () =>
      makeDecodedToken({
        firebase: {
          identities: {},
          sign_in_provider: 'anonymous'
        }
      })
  });

  await assert.rejects(
    () => verifier.verifyToken('anon-token'),
    (error: unknown) => error instanceof AuthError && error.code === 'ANONYMOUS_NOT_ALLOWED'
  );
});

test('createFirebaseTokenVerifier rejects unverified email when required', async () => {
  const verifier = createFirebaseTokenVerifier({
    requireEmailVerified: true,
    verifyIdToken: async () =>
      makeDecodedToken({
        email_verified: false
      })
  });

  await assert.rejects(
    () => verifier.verifyToken('unverified-token'),
    (error: unknown) => error instanceof AuthError && error.code === 'EMAIL_NOT_VERIFIED'
  );
});

test('createFirebaseTokenVerifier rejects invalid UID format', async () => {
  const verifier = createFirebaseTokenVerifier({
    verifyIdToken: async () =>
      makeDecodedToken({
        uid: 'bad/uid/with/slashes'
      })
  });

  await assert.rejects(
    () => verifier.verifyToken('bad-uid-token'),
    (error: unknown) => error instanceof AuthError && error.code === 'INVALID_SUBJECT'
  );
});
