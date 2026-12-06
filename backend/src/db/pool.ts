import pg from 'pg';

const { Pool, types } = pg;

// Return Postgres DATE (OID 1082) as raw YYYY-MM-DD text without local timezone conversion.
types.setTypeParser(1082, (value: string) => value);

export const CLOUD_RUN_POOL_DEFAULTS = {
  max: 5,
  min: 0,
  idleTimeoutMillis: 10_000,
  connectionTimeoutMillis: 3_000,
  statementTimeoutMillis: 10_000
} as const;

export interface DatabasePoolConfig {
  connectionString: string;
  max?: number;
  min?: number;
  idleTimeoutMillis?: number;
  connectionTimeoutMillis?: number;
  statementTimeoutMillis?: number;
}

export function createDatabasePool(config: DatabasePoolConfig): pg.Pool {
  return new Pool({
    connectionString: config.connectionString,
    max: config.max ?? CLOUD_RUN_POOL_DEFAULTS.max,
    min: config.min ?? CLOUD_RUN_POOL_DEFAULTS.min,
    idleTimeoutMillis: config.idleTimeoutMillis ?? CLOUD_RUN_POOL_DEFAULTS.idleTimeoutMillis,
    connectionTimeoutMillis:
      config.connectionTimeoutMillis ?? CLOUD_RUN_POOL_DEFAULTS.connectionTimeoutMillis,
    statement_timeout: config.statementTimeoutMillis ?? CLOUD_RUN_POOL_DEFAULTS.statementTimeoutMillis,
    allowExitOnIdle: true
  });
}
