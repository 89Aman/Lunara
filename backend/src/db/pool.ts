import pg from 'pg';

const { Pool, types } = pg;

// Return Postgres DATE (OID 1082) as raw YYYY-MM-DD text without local timezone conversion.
types.setTypeParser(1082, (value: string) => value);

export interface DatabasePoolConfig {
  connectionString: string;
  max: number;
  idleTimeoutMillis: number;
  connectionTimeoutMillis: number;
  statementTimeoutMillis: number;
}

export function createDatabasePool(config: DatabasePoolConfig): pg.Pool {
  return new Pool({
    connectionString: config.connectionString,
    max: config.max,
    idleTimeoutMillis: config.idleTimeoutMillis,
    connectionTimeoutMillis: config.connectionTimeoutMillis,
    statement_timeout: config.statementTimeoutMillis,
    allowExitOnIdle: true
  });
}
