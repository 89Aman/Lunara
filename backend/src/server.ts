import { ProviderManager } from './ai/provider-manager.js';
import { GeminiProvider } from './ai/providers/gemini.js';
import { GroqProvider } from './ai/providers/groq.js';
import { OllamaProvider } from './ai/providers/ollama.js';
import { OpenRouterProvider } from './ai/providers/openrouter.js';
import { VertexAiProvider } from './ai/providers/vertex.js';
import { buildApp } from './app.js';
import { createFirebaseTokenVerifier } from './auth/firebase-jwt.js';
import { createSupabaseJwtVerifier, type TokenVerifier } from './auth/jwt.js';
import { loadConfig } from './config.js';
import { FirestoreTrackerRepository } from './db/firestore-repository.js';
import { PgTrackerRepository } from './db/pg-repository.js';
import { createDatabasePool } from './db/pool.js';
import type { TrackerRepository } from './db/repository.js';
import { initFirebaseServices } from './firebase/admin.js';
import { SupabaseAuthAdminClient, type AuthAdminClient } from './services/auth-admin.js';
import { FirebaseAuthAdminClient } from './services/firebase-auth-admin.js';
import { FirebaseStorageClient } from './services/firebase-storage.js';
import { SupabaseStorageClient, type StorageClient } from './services/storage.js';

async function main(): Promise<void> {
  const config = loadConfig();

  let repository: TrackerRepository;
  let tokenVerifier: TokenVerifier;
  let storage: StorageClient | null = null;
  let authAdmin: AuthAdminClient | null = null;
  let closePool: (() => Promise<void>) | null = null;

  if (config.backendProvider === 'firebase') {
    const firebase = initFirebaseServices({
      projectId: config.firebaseProjectId,
      storageBucket: config.firebaseStorageBucket
    });
    repository = new FirestoreTrackerRepository(firebase.db, config.firestoreCollectionPrefix);
    tokenVerifier = createFirebaseTokenVerifier({
      auth: firebase.auth,
      requireEmailVerified: config.supabaseRequireEmailVerified
    });
    storage = config.firebaseStorageBucket
      ? new FirebaseStorageClient({
          storage: firebase.storage,
          bucket: config.firebaseStorageBucket,
          prefix: config.firebaseStoragePrefix
        })
      : null;
    authAdmin = new FirebaseAuthAdminClient(firebase.auth);
  } else {
    if (!config.databaseUrl || !config.supabaseUrl) {
      throw new Error('DATABASE_URL and SUPABASE_URL are required when BACKEND_PROVIDER=supabase');
    }

    const pool = createDatabasePool({
      connectionString: config.databaseUrl,
      max: config.dbPoolMax,
      idleTimeoutMillis: config.dbIdleTimeoutMs,
      connectionTimeoutMillis: config.dbConnectionTimeoutMs,
      statementTimeoutMillis: config.dbStatementTimeoutMs
    });
    closePool = () => pool.end();

    repository = new PgTrackerRepository(pool);
    tokenVerifier = createSupabaseJwtVerifier({
      issuer: config.supabaseJwtIssuer,
      audience: config.supabaseJwtAudience,
      jwksUrl: config.supabaseJwksUrl,
      requireEmailVerified: config.supabaseRequireEmailVerified
    });

    storage = config.supabaseServiceRoleKey
      ? new SupabaseStorageClient({
          supabaseUrl: config.supabaseUrl,
          serviceRoleKey: config.supabaseServiceRoleKey,
          bucket: config.exportBucket,
          feedbackBucket: config.feedbackBucket
        })
      : null;

    authAdmin = config.supabaseServiceRoleKey
      ? new SupabaseAuthAdminClient({
          supabaseUrl: config.supabaseUrl,
          serviceRoleKey: config.supabaseServiceRoleKey
        })
      : null;
  }

  const aiProviderManager = new ProviderManager({
    providers: [
      new VertexAiProvider({
        projectId: config.aiVertexProjectId,
        location: config.aiVertexLocation,
        model: config.aiVertexModel,
        enabled: config.aiVertexEnabled
      }),
      new GeminiProvider({
        apiKey: config.aiGeminiApiKey,
        model: config.aiGeminiModel,
        enabled: config.aiGeminiEnabled
      }),
      new OpenRouterProvider({
        apiKey: config.aiOpenrouterApiKey,
        model: config.aiOpenrouterModel,
        enabled: config.aiOpenrouterEnabled
      }),
      new GroqProvider({
        apiKey: config.aiGroqApiKey,
        model: config.aiGroqModel,
        enabled: config.aiGroqEnabled
      }),
      new OllamaProvider({
        baseUrl: config.aiOllamaBaseUrl,
        apiKey: config.aiOllamaApiKey,
        model: config.aiOllamaModel,
        enabled: config.aiOllamaEnabled
      })
    ],
    providerOrder: config.aiProviderOrder,
    maxRetries: config.aiMaxRetries,
    timeoutMs: config.aiRequestTimeoutMs
  });

  const app = await buildApp({
    repository,
    tokenVerifier,
    storage,
    authAdmin,
    logLevel: config.logLevel,
    shareInviteTtlHours: config.shareInviteTtlHours,
    exportTtlHours: config.exportTtlHours,
    freshAuthMaxAgeSeconds: config.freshAuthMaxAgeSeconds,
    rateLimitShareCreateMax: config.rateLimitShareCreateMax,
    rateLimitShareCreateWindowMs: config.rateLimitShareCreateWindowMs,
    rateLimitShareRedeemMax: config.rateLimitShareRedeemMax,
    rateLimitShareRedeemWindowMs: config.rateLimitShareRedeemWindowMs,
    rateLimitChatMax: config.rateLimitChatMax,
    rateLimitChatWindowMs: config.rateLimitChatWindowMs,
    androidAppPackageName: config.androidAppPackageName,
    androidAppSha256CertFingerprints: config.androidAppSha256CertFingerprints,
    inviteFallbackDownloadUrl: config.inviteFallbackDownloadUrl,
    appPublicName: config.appPublicName,
    aiProviderManager
  });

  const shutdown = async (signal: string): Promise<void> => {
    app.log.info({ signal }, 'Shutting down server');
    try {
      await app.close();
      if (closePool) {
        await closePool();
      }
      process.exit(0);
    } catch (error) {
      app.log.error({ err: error }, 'Error during shutdown');
      process.exit(1);
    }
  };

  process.on('SIGTERM', () => {
    void shutdown('SIGTERM');
  });
  process.on('SIGINT', () => {
    void shutdown('SIGINT');
  });

  await app.listen({ host: config.host, port: config.port });
}

main().catch((error) => {
  console.error('Fatal server startup error:', error);
  process.exit(1);
});
