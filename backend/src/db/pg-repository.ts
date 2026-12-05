import type pg from 'pg';
import { computeForecast, FORECAST_MAX_STARTS, toPartnerForecast } from '../domain/forecast.js';
import type { LocalDate } from '../domain/date.js';
import type {
  DeletionRecord,
  PeriodRecord,
  PeriodUpsertInput,
  PeriodUpsertResult,
  ShareRecord
} from '../domain/types.js';
import type {
  OwnerExportSnapshot,
  SharedReadResult,
  ShareCreateResult,
  ShareRedeemResult,
  ShareRevokeResult,
  ShareUpdateResult,
  TrackerRepository
} from './repository.js';

interface PeriodRow {
  id: string;
  owner_id: string;
  starts_on: string;
  ends_on: string | null;
  revision: string | number;
  deleted: boolean;
}

interface ShareRow {
  id: string;
  owner_id: string;
  partner_id: string | null;
  expires_at: Date | string;
  show_window: boolean;
  support_request: string | null;
  revoked_at: Date | string | null;
}

interface DeletionRow {
  owner_id: string;
  requested_at: Date | string;
}

function mapPeriodRow(row: PeriodRow): PeriodRecord {
  return {
    id: row.id,
    ownerId: row.owner_id,
    startsOn: row.starts_on,
    endsOn: row.ends_on,
    revision: Number(row.revision),
    deleted: row.deleted
  };
}

function toIsoString(value: Date | string): string {
  return value instanceof Date ? value.toISOString() : new Date(value).toISOString();
}

function mapShareRow(row: ShareRow): ShareRecord {
  return {
    id: row.id,
    ownerId: row.owner_id,
    partnerId: row.partner_id,
    expiresAt: toIsoString(row.expires_at),
    showWindow: row.show_window,
    supportRequest: row.support_request,
    revokedAt: row.revoked_at === null ? null : toIsoString(row.revoked_at)
  };
}

function isPgErrorWithCode(error: unknown, code: string): boolean {
  return (
    typeof error === 'object' &&
    error !== null &&
    'code' in error &&
    (error as { code?: unknown }).code === code
  );
}

export class PgTrackerRepository implements TrackerRepository {
  private readonly pool: pg.Pool;

  constructor(pool: pg.Pool) {
    this.pool = pool;
  }

  private async withTransaction<T>(fn: (client: pg.PoolClient) => Promise<T>): Promise<T> {
    const client = await this.pool.connect();
    try {
      await client.query('BEGIN');
      const result = await fn(client);
      await client.query('COMMIT');
      return result;
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    } finally {
      client.release();
    }
  }

  private async isDeletionPendingClient(client: pg.PoolClient, ownerId: string): Promise<boolean> {
    const res = await client.query<{ exists: boolean }>(
      'SELECT EXISTS (SELECT 1 FROM tracker.deletions WHERE owner_id = $1) AS exists',
      [ownerId]
    );
    return res.rows[0]?.exists ?? false;
  }

  async isDeletionPending(ownerId: string): Promise<boolean> {
    const res = await this.pool.query<{ exists: boolean }>(
      'SELECT EXISTS (SELECT 1 FROM tracker.deletions WHERE owner_id = $1) AS exists',
      [ownerId]
    );
    return res.rows[0]?.exists ?? false;
  }

  async listOwnerPeriods(
    ownerId: string
  ): Promise<{ status: 'ok'; periods: PeriodRecord[] } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<PeriodRow>(
        `SELECT id, owner_id, starts_on::text AS starts_on, ends_on::text AS ends_on, revision, deleted
         FROM tracker.periods
         WHERE owner_id = $1
         ORDER BY starts_on DESC, id ASC`,
        [ownerId]
      );
      return { status: 'ok', periods: res.rows.map(mapPeriodRow) };
    });
  }

  async listOwnerActiveStarts(
    ownerId: string,
    limit: number
  ): Promise<{ status: 'ok'; starts: LocalDate[] } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<{ starts_on: string }>(
        `SELECT starts_on::text AS starts_on
         FROM tracker.periods
         WHERE owner_id = $1 AND NOT deleted
         ORDER BY starts_on DESC
         LIMIT $2`,
        [ownerId, limit]
      );
      return { status: 'ok', starts: res.rows.map((r) => r.starts_on) };
    });
  }

  async upsertPeriod(input: PeriodUpsertInput): Promise<PeriodUpsertResult> {
    return this.withTransaction(async (client) => {
      // Serialize overlapping-period validation and lifecycle checks per owner.
      await client.query('SELECT pg_advisory_xact_lock(hashtextextended($1::text, 1001))', [
        input.ownerId
      ]);

      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const existingRes = await client.query<PeriodRow>(
        `SELECT id, owner_id, starts_on::text AS starts_on, ends_on::text AS ends_on, revision, deleted
         FROM tracker.periods
         WHERE id = $1
         FOR UPDATE`,
        [input.id]
      );
      const existingRow = existingRes.rows[0];

      // Never leak or overwrite another owner's UUID.
      if (existingRow && existingRow.owner_id !== input.ownerId) {
        return { status: 'conflict', current: null };
      }

      if (!existingRow) {
        if (input.expectedRevision !== 0) {
          return { status: 'conflict', current: null };
        }

        if (!input.deleted) {
          const overlap = await client.query<{ exists: boolean }>(
            `SELECT EXISTS (
               SELECT 1
               FROM tracker.periods
               WHERE owner_id = $1
                 AND NOT deleted
                 AND starts_on <= COALESCE($3::date, $2::date)
                 AND COALESCE(ends_on, starts_on) >= $2::date
             ) AS exists`,
            [input.ownerId, input.startsOn, input.endsOn]
          );
          if (overlap.rows[0]?.exists) {
            return { status: 'overlap' };
          }
        }

        const inserted = await client.query<PeriodRow>(
          `INSERT INTO tracker.periods (id, owner_id, starts_on, ends_on, revision, deleted)
           VALUES ($1, $2, $3::date, $4::date, 1, $5)
           RETURNING id, owner_id, starts_on::text AS starts_on, ends_on::text AS ends_on, revision, deleted`,
          [input.id, input.ownerId, input.startsOn, input.endsOn, input.deleted]
        );
        return { status: 'created', period: mapPeriodRow(inserted.rows[0]!) };
      }

      const current = mapPeriodRow(existingRow);
      if (current.revision !== input.expectedRevision) {
        return { status: 'conflict', current };
      }

      if (!input.deleted) {
        const overlap = await client.query<{ exists: boolean }>(
          `SELECT EXISTS (
             SELECT 1
             FROM tracker.periods
             WHERE owner_id = $1
               AND id <> $2
               AND NOT deleted
               AND starts_on <= COALESCE($4::date, $3::date)
               AND COALESCE(ends_on, starts_on) >= $3::date
           ) AS exists`,
          [input.ownerId, input.id, input.startsOn, input.endsOn]
        );
        if (overlap.rows[0]?.exists) {
          return { status: 'overlap' };
        }
      }

      const updated = await client.query<PeriodRow>(
        `UPDATE tracker.periods
         SET starts_on = $3::date,
             ends_on = $4::date,
             deleted = $5,
             revision = revision + 1
         WHERE id = $1 AND owner_id = $2
         RETURNING id, owner_id, starts_on::text AS starts_on, ends_on::text AS ends_on, revision, deleted`,
        [input.id, input.ownerId, input.startsOn, input.endsOn, input.deleted]
      );
      return { status: 'updated', period: mapPeriodRow(updated.rows[0]!) };
    });
  }

  async createShare(input: {
    ownerId: string;
    inviteDigest: Buffer;
    expiresAt: Date;
    showWindow: boolean;
    supportRequest: string | null;
  }): Promise<ShareCreateResult> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<ShareRow>(
        `INSERT INTO tracker.shares (owner_id, invite_digest, expires_at, show_window, support_request)
         VALUES ($1, $2, $3, $4, $5)
         RETURNING id, owner_id, partner_id, expires_at, show_window, support_request, revoked_at`,
        [input.ownerId, input.inviteDigest, input.expiresAt, input.showWindow, input.supportRequest]
      );
      return { status: 'created', share: mapShareRow(res.rows[0]!) };
    });
  }

  async listOwnerShares(
    ownerId: string
  ): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<ShareRow>(
        `SELECT id, owner_id, partner_id, expires_at, show_window, support_request, revoked_at
         FROM tracker.shares
         WHERE owner_id = $1 AND revoked_at IS NULL
         ORDER BY expires_at DESC`,
        [ownerId]
      );
      return { status: 'ok', shares: res.rows.map(mapShareRow) };
    });
  }

  async redeemShare(input: {
    partnerId: string;
    inviteDigest: Buffer;
    now: Date;
  }): Promise<ShareRedeemResult> {
    try {
      return await this.withTransaction(async (client) => {
        if (await this.isDeletionPendingClient(client, input.partnerId)) {
          return { status: 'deletion_pending' };
        }

        const res = await client.query<ShareRow>(
          `UPDATE tracker.shares s
           SET partner_id = $2
           WHERE s.invite_digest = $1
             AND s.partner_id IS NULL
             AND s.revoked_at IS NULL
             AND s.expires_at > $3
             AND s.owner_id <> $2
             AND NOT EXISTS (
               SELECT 1 FROM tracker.deletions d WHERE d.owner_id = s.owner_id
             )
           RETURNING s.id, s.owner_id, s.partner_id, s.expires_at, s.show_window, s.support_request, s.revoked_at`,
          [input.inviteDigest, input.partnerId, input.now]
        );

        const row = res.rows[0];
        if (!row) {
          return { status: 'unavailable' };
        }
        return { status: 'redeemed', share: mapShareRow(row) };
      });
    } catch (error) {
      if (isPgErrorWithCode(error, '23505')) {
        return { status: 'already_connected' };
      }
      throw error;
    }
  }

  async updateShare(input: {
    shareId: string;
    ownerId: string;
    showWindow: boolean;
    supportRequest: string | null;
  }): Promise<ShareUpdateResult> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<ShareRow>(
        `UPDATE tracker.shares
         SET show_window = $3,
             support_request = $4
         WHERE id = $1 AND owner_id = $2 AND revoked_at IS NULL
         RETURNING id, owner_id, partner_id, expires_at, show_window, support_request, revoked_at`,
        [input.shareId, input.ownerId, input.showWindow, input.supportRequest]
      );
      const row = res.rows[0];
      if (!row) {
        return { status: 'not_found' };
      }
      return { status: 'updated', share: mapShareRow(row) };
    });
  }

  async revokeShare(input: {
    shareId: string;
    actingUserId: string;
    now: Date;
  }): Promise<ShareRevokeResult> {
    const res = await this.pool.query<{ id: string; revoked_at: Date | string }>(
      `UPDATE tracker.shares
       SET revoked_at = $3
       WHERE id = $1
         AND revoked_at IS NULL
         AND (owner_id = $2 OR partner_id = $2)
       RETURNING id, revoked_at`,
      [input.shareId, input.actingUserId, input.now]
    );

    const row = res.rows[0];
    if (!row) {
      return { status: 'not_found' };
    }
    return { status: 'revoked', id: row.id, revokedAt: toIsoString(row.revoked_at) };
  }

  async getSharedView(input: {
    shareId: string;
    partnerId: string;
  }): Promise<SharedReadResult> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.partnerId)) {
        return { status: 'not_found' };
      }

      const shareRes = await client.query<{
        id: string;
        owner_id: string;
        show_window: boolean;
        support_request: string | null;
      }>(
        `SELECT s.id, s.owner_id, s.show_window, s.support_request
         FROM tracker.shares s
         WHERE s.id = $1
           AND s.partner_id = $2
           AND s.revoked_at IS NULL
           AND NOT EXISTS (
             SELECT 1 FROM tracker.deletions d WHERE d.owner_id = s.owner_id
           )`,
        [input.shareId, input.partnerId]
      );

      const share = shareRes.rows[0];
      if (!share) {
        return { status: 'not_found' };
      }

      let forecast = null;
      if (share.show_window) {
        const startsRes = await client.query<{ starts_on: string }>(
          `SELECT starts_on::text AS starts_on
           FROM tracker.periods
           WHERE owner_id = $1 AND NOT deleted
           ORDER BY starts_on DESC
           LIMIT $2`,
          [share.owner_id, FORECAST_MAX_STARTS]
        );
        const ownerForecast = computeForecast(startsRes.rows.map((r) => r.starts_on));
        forecast = toPartnerForecast(ownerForecast);
      }

      return {
        status: 'ok',
        view: {
          id: share.id,
          forecast,
          supportRequest: share.support_request
        }
      };
    });
  }

  async runOwnerExport<T>(
    ownerId: string,
    exporter: (snapshot: OwnerExportSnapshot) => Promise<T>
  ): Promise<{ status: 'ok'; value: T } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      // Serialize export generation with account deletion per owner.
      await client.query('SELECT pg_advisory_xact_lock(hashtextextended($1::text, 2002))', [
        ownerId
      ]);

      if (await this.isDeletionPendingClient(client, ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<PeriodRow>(
        `SELECT id, owner_id, starts_on::text AS starts_on, ends_on::text AS ends_on, revision, deleted
         FROM tracker.periods
         WHERE owner_id = $1
         ORDER BY starts_on DESC, id ASC`,
        [ownerId]
      );

      const value = await exporter({ periods: res.rows.map(mapPeriodRow) });
      return { status: 'ok', value };
    });
  }

  async markAccountDeletionPending(ownerId: string, now: Date): Promise<DeletionRecord> {
    return this.withTransaction(async (client) => {
      await client.query('SELECT pg_advisory_xact_lock(hashtextextended($1::text, 2002))', [
        ownerId
      ]);

      const res = await client.query<DeletionRow>(
        `INSERT INTO tracker.deletions (owner_id, requested_at)
         VALUES ($1, $2)
         ON CONFLICT (owner_id) DO UPDATE SET owner_id = tracker.deletions.owner_id
         RETURNING owner_id, requested_at`,
        [ownerId, now]
      );

      const row = res.rows[0]!;
      return {
        ownerId: row.owner_id,
        requestedAt: toIsoString(row.requested_at)
      };
    });
  }

  async listPendingDeletions(limit = 100): Promise<DeletionRecord[]> {
    const res = await this.pool.query<DeletionRow>(
      `SELECT owner_id, requested_at
       FROM tracker.deletions
       ORDER BY requested_at ASC
       LIMIT $1`,
      [limit]
    );
    return res.rows.map((row) => ({
      ownerId: row.owner_id,
      requestedAt: toIsoString(row.requested_at)
    }));
  }

  async completeAccountDeletionCleanup(ownerId: string): Promise<void> {
    // Auth user deletion cascades tracker tables; this removes any residual rows if Auth user was already deleted.
    await this.withTransaction(async (client) => {
      await client.query('DELETE FROM tracker.periods WHERE owner_id = $1', [ownerId]);
      await client.query('DELETE FROM tracker.shares WHERE owner_id = $1 OR partner_id = $1', [
        ownerId
      ]);
      await client.query('DELETE FROM tracker.deletions WHERE owner_id = $1', [ownerId]);
    });
  }
}
