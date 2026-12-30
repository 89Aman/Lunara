import { loadConfig } from '../config.js';
import { FirestoreTrackerRepository } from '../db/firestore-repository.js';
import { PgTrackerRepository } from '../db/pg-repository.js';
import { createDatabasePool } from '../db/pool.js';
import type { TrackerRepository } from '../db/repository.js';
import { initFirebaseServices } from '../firebase/admin.js';
import { SupabaseAuthAdminClient, type AuthAdminClient } from '../services/auth-admin.js';
import { runCleanupJob } from '../services/cleanup.js';
import { FirebaseAuthAdminClient } from '../services/firebase-auth-admin.js';
import { FirebaseStorageClient } from '../services/firebase-storage.js';
import { SupabaseStorageClient, type StorageClient } from '../services/storage.js';

async function main(): Promise<void> {
  const config = loadConfig();

  let repository: TrackerRepository;
  let storage: StorageClient;
  let authAdmin: AuthAdminClient;
  let closePool: (() => Promise<void>) | null = null;

  if (config.backendProvider === 'firebase') {
    if (!config.firebaseStorageBucket) {
      throw new Error('FIREBASE_STORAGE_BUCKET is required for the Firebase cleanup job');
    }
    const firebase = initFirebaseServices({
      projectId: config.firebaseProjectId,
      storageBucket: config.firebaseStorageBucket
    });
    repository = new FirestoreTrackerRepository(firebase.db, config.firestoreCollectionPrefix);
    storage = new FirebaseStorageClient({
      storage: firebase.storage,
      bucket: config.firebaseStorageBucket,
      prefix: config.firebaseStoragePrefix
    });
    authAdmin = new FirebaseAuthAdminClient(firebase.auth);
  } else {
    if (!config.databaseUrl || !config.supabaseUrl || !config.supabaseServiceRoleKey) {
      throw new Error(
        'DATABASE_URL, SUPABASE_URL, and SUPABASE_SERVICE_ROLE_KEY are required for the Supabase cleanup job'
      );
    }

    const pool = createDatabasePool({
      connectionString: config.databaseUrl,
      max: Math.min(config.dbPoolMax, 4),
      idleTimeoutMillis: config.dbIdleTimeoutMs,
      connectionTimeoutMillis: config.dbConnectionTimeoutMs,
      statementTimeoutMillis: config.dbStatementTimeoutMs
    });
    closePool = () => pool.end();

    repository = new PgTrackerRepository(pool);
    storage = new SupabaseStorageClient({
      supabaseUrl: config.supabaseUrl,
      serviceRoleKey: config.supabaseServiceRoleKey,
      bucket: config.exportBucket
    });
    authAdmin = new SupabaseAuthAdminClient({
      supabaseUrl: config.supabaseUrl,
      serviceRoleKey: config.supabaseServiceRoleKey
    });
  }

  try {
    const summary = await runCleanupJob({
      repository,
      storage,
      authAdmin,
      exportTtlHours: config.exportTtlHours,
      onError({ step, error }) {
        console.error(
          JSON.stringify({
            level: 'error',
            step,
            message: error instanceof Error ? error.message : 'Unknown cleanup error'
          })
        );
      }
    });

    console.log(JSON.stringify({ level: 'info', event: 'cleanup_completed', summary }));

    if (summary.deletionsFailed > 0) {
      process.exitCode = 1;
    }
  } finally {
    if (closePool) {
      await closePool();
    }
  }
}

main().catch((error) => {
  console.error(
    JSON.stringify({
      level: 'fatal',
      event: 'cleanup_failed',
      message: error instanceof Error ? error.message : 'Unknown fatal error'
    })
  );
  process.exit(1);
});
