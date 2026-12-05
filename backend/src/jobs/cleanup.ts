import { loadConfig } from '../config.js';
import { PgTrackerRepository } from '../db/pg-repository.js';
import { createDatabasePool } from '../db/pool.js';
import { SupabaseAuthAdminClient } from '../services/auth-admin.js';
import { runCleanupJob } from '../services/cleanup.js';
import { SupabaseStorageClient } from '../services/storage.js';

async function main(): Promise<void> {
  const config = loadConfig();

  if (!config.supabaseServiceRoleKey) {
    throw new Error('SUPABASE_SERVICE_ROLE_KEY is required for the privileged cleanup job');
  }

  const pool = createDatabasePool({
    connectionString: config.databaseUrl,
    max: Math.min(config.dbPoolMax, 4),
    idleTimeoutMillis: config.dbIdleTimeoutMs,
    connectionTimeoutMillis: config.dbConnectionTimeoutMs,
    statementTimeoutMillis: config.dbStatementTimeoutMs
  });

  try {
    const repository = new PgTrackerRepository(pool);
    const storage = new SupabaseStorageClient({
      supabaseUrl: config.supabaseUrl,
      serviceRoleKey: config.supabaseServiceRoleKey,
      bucket: config.exportBucket
    });
    const authAdmin = new SupabaseAuthAdminClient({
      supabaseUrl: config.supabaseUrl,
      serviceRoleKey: config.supabaseServiceRoleKey
    });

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
    await pool.end();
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
