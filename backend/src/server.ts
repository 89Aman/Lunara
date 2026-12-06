import { buildApp } from './app.js';
import { createSupabaseJwtVerifier } from './auth/jwt.js';
import { loadConfig } from './config.js';
import { PgTrackerRepository } from './db/pg-repository.js';
import { createDatabasePool } from './db/pool.js';
import { SupabaseAuthAdminClient } from './services/auth-admin.js';
import { SupabaseStorageClient } from './services/storage.js';

async function main(): Promise<void> {
  const config = loadConfig();

  const pool = createDatabasePool({
    connectionString: config.databaseUrl,
    max: config.dbPoolMax,
    idleTimeoutMillis: config.dbIdleTimeoutMs,
    connectionTimeoutMillis: config.dbConnectionTimeoutMs,
    statementTimeoutMillis: config.dbStatementTimeoutMs
  });

  const repository = new PgTrackerRepository(pool);
  const tokenVerifier = createSupabaseJwtVerifier({
    issuer: config.supabaseJwtIssuer,
    audience: config.supabaseJwtAudience,
    jwksUrl: config.supabaseJwksUrl,
    requireEmailVerified: config.supabaseRequireEmailVerified
  });

  const storage = config.supabaseServiceRoleKey
    ? new SupabaseStorageClient({
        supabaseUrl: config.supabaseUrl,
        serviceRoleKey: config.supabaseServiceRoleKey,
        bucket: config.exportBucket,
        feedbackBucket: config.feedbackBucket
      })
    : null;

  const authAdmin = config.supabaseServiceRoleKey
    ? new SupabaseAuthAdminClient({
        supabaseUrl: config.supabaseUrl,
        serviceRoleKey: config.supabaseServiceRoleKey
      })
    : null;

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
    androidAppPackageName: config.androidAppPackageName,
    androidAppSha256CertFingerprints: config.androidAppSha256CertFingerprints,
    inviteFallbackDownloadUrl: config.inviteFallbackDownloadUrl,
    appPublicName: config.appPublicName
  });

  const shutdown = async (signal: string): Promise<void> => {
    app.log.info({ signal }, 'Shutting down server');
    try {
      await app.close();
      await pool.end();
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
