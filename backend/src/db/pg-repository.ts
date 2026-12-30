import { randomUUID } from 'node:crypto';
import type pg from 'pg';
import { filterCareProducts, isCarePeriodActive } from '../domain/care.js';
import { computeForecast, FORECAST_MAX_STARTS, toPartnerForecast } from '../domain/forecast.js';
import type { LocalDate } from '../domain/date.js';
import type {
  CarePreferences,
  CareProduct,
  DailyLogRecord,
  DailyLogUpsertInput,
  DailyLogUpsertResult,
  DeletionRecord,
  OnboardingState,
  OwnerBootstrapOptions,
  PeriodRecord,
  PeriodUpsertInput,
  PeriodUpsertResult,
  ProfileSettingsUpdateInput,
  ProfileSettingsUpdateResult,
  ShareRecord
} from '../domain/types.js';
import type {
  OnboardingCompleteResult,
  OwnerBootstrapResult,
  OwnerExportSnapshot,
  OwnerSyncVersionResult,
  SharedCareReadResult,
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
  show_care: boolean;
  support_request: string | null;
  revoked_at: Date | string | null;
}

interface ProfileRow {
  owner_id: string;
  onboarding_completed_at: Date | string | null;
  usual_cycle_length: number | null;
  irregular_mode: boolean;
  sync_version: string | number;
  time_zone: string;
}

interface DailyLogRow {
  log_date: string;
  flow: number;
  pain: number;
  mood_mask: number;
  symptom_mask: number;
  custom_tags: string[];
  note: string | null;
  revision: number | string;
  deleted: boolean;
  updated_at: Date | string;
}

interface BootstrapRow {
  deletion_pending: boolean;
  sync_version: string | number;
  onboarding_completed: boolean;
  usual_cycle_length: number | null;
  irregular_mode: boolean;
  periods: Array<{
    id: string;
    ownerId: string;
    startsOn: string;
    endsOn: string | null;
    revision: number | string;
    deleted: boolean;
  }>;
  daily_logs: Array<{
    logDate: string;
    flow: number;
    pain: number;
    moodMask: number;
    symptomMask: number;
    customTags: string[];
    note: string | null;
    revision: number | string;
    deleted: boolean;
    updatedAt: Date | string;
  }>;
  hidden_categories: string[];
  shares: Array<{
    id: string;
    ownerId: string;
    partnerId: string | null;
    expiresAt: Date | string;
    showWindow: boolean;
    showCare: boolean;
    supportRequest: string | null;
    revokedAt: Date | string | null;
  }>;
}

interface CareProductRow {
  id: string;
  name: string;
  pack_size: string;
  category: string;
  url: string;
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
    showCare: row.show_care,
    supportRequest: row.support_request,
    revokedAt: row.revoked_at === null ? null : toIsoString(row.revoked_at)
  };
}

function mapCareProductRow(row: CareProductRow): CareProduct {
  return {
    id: row.id,
    name: row.name,
    packSize: row.pack_size,
    category: row.category,
    url: row.url
  };
}

function mapDailyLogRow(row: DailyLogRow): DailyLogRecord {
  return {
    logDate: row.log_date,
    flow: Number(row.flow),
    pain: Number(row.pain),
    moodMask: Number(row.mood_mask),
    symptomMask: Number(row.symptom_mask),
    customTags: Array.isArray(row.custom_tags) ? row.custom_tags : [],
    note: row.note,
    revision: Number(row.revision),
    deleted: row.deleted,
    updatedAt: toIsoString(row.updated_at)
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

  private async bumpSyncVersionClient(
    client: pg.PoolClient,
    ownerId: string,
    now?: Date
  ): Promise<number> {
    const res = await client.query<{ sync_version: string | number }>(
      `INSERT INTO tracker.profiles (owner_id, sync_version, updated_at)
       VALUES ($1, 2, COALESCE($2, now()))
       ON CONFLICT (owner_id) DO UPDATE
       SET sync_version = tracker.profiles.sync_version + 1,
           updated_at = COALESCE($2, now())
       RETURNING sync_version`,
      [ownerId, now ?? null]
    );
    return Number(res.rows[0]!.sync_version);
  }

  async isDeletionPending(ownerId: string): Promise<boolean> {
    const res = await this.pool.query<{ exists: boolean }>(
      'SELECT EXISTS (SELECT 1 FROM tracker.deletions WHERE owner_id = $1) AS exists',
      [ownerId]
    );
    return res.rows[0]?.exists ?? false;
  }

  async getOwnerSyncVersion(ownerId: string): Promise<OwnerSyncVersionResult> {
    const res = await this.pool.query<{
      deletion_pending: boolean;
      sync_version: string | number;
    }>(
      `SELECT
         EXISTS (SELECT 1 FROM tracker.deletions WHERE owner_id = $1) AS deletion_pending,
         COALESCE((SELECT sync_version FROM tracker.profiles WHERE owner_id = $1), 1) AS sync_version`,
      [ownerId]
    );
    const row = res.rows[0];
    if (row?.deletion_pending) {
      return { status: 'deletion_pending' };
    }
    return {
      status: 'ok',
      syncVersion: Number(row?.sync_version ?? 1)
    };
  }

  async getOwnerBootstrap(
    ownerId: string,
    options?: OwnerBootstrapOptions
  ): Promise<OwnerBootstrapResult> {
    const res = await this.pool.query<BootstrapRow>(
      `WITH del AS (
         SELECT EXISTS (SELECT 1 FROM tracker.deletions WHERE owner_id = $1) AS pending
       ),
       prof AS (
         SELECT onboarding_completed_at, usual_cycle_length, irregular_mode, sync_version
         FROM tracker.profiles
         WHERE owner_id = $1
       ),
       per AS (
         SELECT COALESCE(
           json_agg(
             json_build_object(
               'id', p.id,
               'ownerId', p.owner_id,
               'startsOn', p.starts_on::text,
               'endsOn', p.ends_on::text,
               'revision', p.revision,
               'deleted', p.deleted
             )
             ORDER BY p.starts_on DESC, p.id ASC
           ),
           '[]'::json
         ) AS items
         FROM tracker.periods p
         WHERE p.owner_id = $1
       ),
       logs AS (
         SELECT COALESCE(
           json_agg(
             json_build_object(
               'logDate', d.log_date::text,
               'flow', d.flow,
               'pain', d.pain,
               'moodMask', d.mood_mask,
               'symptomMask', d.symptom_mask,
               'customTags', d.custom_tags,
               'note', d.note,
               'revision', d.revision,
               'deleted', d.deleted,
               'updatedAt', d.updated_at
             )
             ORDER BY d.log_date DESC
           ),
           '[]'::json
         ) AS items
         FROM tracker.daily_logs d
         WHERE d.owner_id = $1
           AND d.log_date >= COALESCE($2::date, current_date - 180)
       ),
       pref AS (
         SELECT hidden_categories
         FROM tracker.care_preferences
         WHERE owner_id = $1
       ),
       sh AS (
         SELECT COALESCE(
           json_agg(
             json_build_object(
               'id', s.id,
               'ownerId', s.owner_id,
               'partnerId', s.partner_id,
               'expiresAt', s.expires_at,
               'showWindow', s.show_window,
               'showCare', s.show_care,
               'supportRequest', s.support_request,
               'revokedAt', s.revoked_at
             )
             ORDER BY s.expires_at ASC, s.id ASC
           ),
           '[]'::json
         ) AS items
         FROM tracker.shares s
         WHERE s.owner_id = $1 AND s.revoked_at IS NULL
       )
       SELECT
         del.pending AS deletion_pending,
         COALESCE((SELECT sync_version FROM prof), 1) AS sync_version,
         (SELECT onboarding_completed_at FROM prof) IS NOT NULL AS onboarding_completed,
         (SELECT usual_cycle_length FROM prof) AS usual_cycle_length,
         COALESCE((SELECT irregular_mode FROM prof), false) AS irregular_mode,
         per.items AS periods,
         logs.items AS daily_logs,
         COALESCE((SELECT hidden_categories FROM pref), '{}'::text[]) AS hidden_categories,
         sh.items AS shares
       FROM del, per, logs, sh`,
      [ownerId, options?.dailyLogsSince ?? null]
    );

    const row = res.rows[0]!;
    if (row.deletion_pending) {
      return { status: 'deletion_pending' };
    }

    const onboarding: OnboardingState = {
      completed: row.onboarding_completed,
      usualCycleLength: row.usual_cycle_length,
      irregularMode: row.irregular_mode
    };
    const periods: PeriodRecord[] = (row.periods ?? []).map((p) => ({
      id: p.id,
      ownerId: p.ownerId,
      startsOn: p.startsOn,
      endsOn: p.endsOn,
      revision: Number(p.revision),
      deleted: p.deleted
    }));
    const dailyLogs: DailyLogRecord[] = (row.daily_logs ?? []).map((d) => ({
      logDate: d.logDate,
      flow: Number(d.flow),
      pain: Number(d.pain),
      moodMask: Number(d.moodMask),
      symptomMask: Number(d.symptomMask),
      customTags: Array.isArray(d.customTags) ? d.customTags : [],
      note: d.note,
      revision: Number(d.revision),
      deleted: d.deleted,
      updatedAt: toIsoString(d.updatedAt)
    }));
    const starts = periods
      .filter((p) => !p.deleted)
      .slice(0, FORECAST_MAX_STARTS)
      .map((p) => p.startsOn);
    const forecast = computeForecast(starts, onboarding.usualCycleLength);
    const carePreferences: CarePreferences = {
      hiddenCategories: row.hidden_categories ?? []
    };
    const shares: ShareRecord[] = (row.shares ?? []).map((s) => ({
      id: s.id,
      ownerId: s.ownerId,
      partnerId: s.partnerId,
      expiresAt: toIsoString(s.expiresAt),
      showWindow: s.showWindow,
      showCare: s.showCare,
      supportRequest: s.supportRequest,
      revokedAt: s.revokedAt === null ? null : toIsoString(s.revokedAt)
    }));

    return {
      status: 'ok',
      data: {
        syncVersion: Number(row.sync_version),
        onboarding,
        periods,
        dailyLogs,
        forecast,
        carePreferences,
        shares
      }
    };
  }

  async updateProfileSettings(
    input: ProfileSettingsUpdateInput
  ): Promise<ProfileSettingsUpdateResult> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const hasUsualCycleLength = input.usualCycleLength !== undefined;
      const res = await client.query<{
        onboarding_completed_at: Date | string | null;
        usual_cycle_length: number | null;
        irregular_mode: boolean;
        sync_version: string | number;
      }>(
        `INSERT INTO tracker.profiles (
           owner_id, usual_cycle_length, irregular_mode, time_zone, sync_version, updated_at
         )
         VALUES (
           $1,
           CASE WHEN $2 THEN $3::integer ELSE NULL END,
           COALESCE($4::boolean, false),
           COALESCE($5::text, 'UTC'),
           2,
           $6
         )
         ON CONFLICT (owner_id) DO UPDATE
         SET usual_cycle_length = CASE WHEN $2 THEN $3::integer ELSE tracker.profiles.usual_cycle_length END,
             irregular_mode = COALESCE($4::boolean, tracker.profiles.irregular_mode),
             time_zone = COALESCE($5::text, tracker.profiles.time_zone),
             sync_version = tracker.profiles.sync_version + 1,
             updated_at = EXCLUDED.updated_at
         RETURNING onboarding_completed_at, usual_cycle_length, irregular_mode, sync_version`,
        [
          input.ownerId,
          hasUsualCycleLength,
          input.usualCycleLength ?? null,
          input.irregularMode ?? null,
          input.timeZone ?? null,
          input.now
        ]
      );

      const row = res.rows[0]!;
      return {
        status: 'ok',
        onboarding: {
          completed: row.onboarding_completed_at != null,
          usualCycleLength: row.usual_cycle_length,
          irregularMode: row.irregular_mode
        },
        syncVersion: Number(row.sync_version)
      };
    });
  }

  async listOwnerDailyLogs(
    ownerId: string,
    range: { from: LocalDate; to: LocalDate }
  ): Promise<{ status: 'ok'; dailyLogs: DailyLogRecord[] } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<DailyLogRow>(
        `SELECT log_date::text AS log_date, flow, pain, mood_mask, symptom_mask,
                custom_tags, note, revision, deleted, updated_at
         FROM tracker.daily_logs
         WHERE owner_id = $1
           AND log_date >= $2::date
           AND log_date <= $3::date
         ORDER BY log_date DESC`,
        [ownerId, range.from, range.to]
      );

      return { status: 'ok', dailyLogs: res.rows.map(mapDailyLogRow) };
    });
  }

  async upsertDailyLog(input: DailyLogUpsertInput): Promise<DailyLogUpsertResult> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const existingRes = await client.query<DailyLogRow>(
        `SELECT log_date::text AS log_date, flow, pain, mood_mask, symptom_mask,
                custom_tags, note, revision, deleted, updated_at
         FROM tracker.daily_logs
         WHERE owner_id = $1 AND log_date = $2::date
         FOR UPDATE`,
        [input.ownerId, input.logDate]
      );
      const existingRow = existingRes.rows[0];

      if (!existingRow) {
        if (input.expectedRevision !== 0) {
          return { status: 'conflict', current: null };
        }

        const inserted = await client.query<DailyLogRow>(
          `INSERT INTO tracker.daily_logs (
             owner_id, log_date, flow, pain, mood_mask, symptom_mask,
             custom_tags, note, revision, deleted, updated_at
           )
           VALUES ($1, $2::date, $3, $4, $5, $6, $7::text[], $8, 1, $9, $10)
           RETURNING log_date::text AS log_date, flow, pain, mood_mask, symptom_mask,
                     custom_tags, note, revision, deleted, updated_at`,
          [
            input.ownerId,
            input.logDate,
            input.flow,
            input.pain,
            input.moodMask,
            input.symptomMask,
            input.customTags,
            input.note,
            input.deleted,
            input.now
          ]
        );
        const syncVersion = await this.bumpSyncVersionClient(client, input.ownerId, input.now);
        return {
          status: 'created',
          dailyLog: mapDailyLogRow(inserted.rows[0]!),
          syncVersion
        };
      }

      const current = mapDailyLogRow(existingRow);
      if (current.revision !== input.expectedRevision) {
        return { status: 'conflict', current };
      }

      const updated = await client.query<DailyLogRow>(
        `UPDATE tracker.daily_logs
         SET flow = $3,
             pain = $4,
             mood_mask = $5,
             symptom_mask = $6,
             custom_tags = $7::text[],
             note = $8,
             deleted = $9,
             revision = revision + 1,
             updated_at = $10
         WHERE owner_id = $1 AND log_date = $2::date
         RETURNING log_date::text AS log_date, flow, pain, mood_mask, symptom_mask,
                   custom_tags, note, revision, deleted, updated_at`,
        [
          input.ownerId,
          input.logDate,
          input.flow,
          input.pain,
          input.moodMask,
          input.symptomMask,
          input.customTags,
          input.note,
          input.deleted,
          input.now
        ]
      );
      const syncVersion = await this.bumpSyncVersionClient(client, input.ownerId, input.now);
      return {
        status: 'updated',
        dailyLog: mapDailyLogRow(updated.rows[0]!),
        syncVersion
      };
    });
  }

  async getOnboarding(
    ownerId: string
  ): Promise<{ status: 'ok'; onboarding: OnboardingState } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<ProfileRow>(
        `SELECT owner_id, onboarding_completed_at, usual_cycle_length, irregular_mode, sync_version, time_zone
         FROM tracker.profiles
         WHERE owner_id = $1`,
        [ownerId]
      );
      const row = res.rows[0];
      return {
        status: 'ok',
        onboarding: {
          completed: row?.onboarding_completed_at != null,
          usualCycleLength: row?.usual_cycle_length ?? null,
          irregularMode: row?.irregular_mode ?? false
        }
      };
    });
  }

  async completeOnboarding(input: {
    ownerId: string;
    usualCycleLength: number | null;
    startDate: LocalDate | null;
    timeZone?: string | undefined;
    now: Date;
  }): Promise<OnboardingCompleteResult> {
    return this.withTransaction(async (client) => {
      await client.query('SELECT pg_advisory_xact_lock(hashtextextended($1::text, 1001))', [
        input.ownerId
      ]);

      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const profileRes = await client.query<ProfileRow>(
        `SELECT owner_id, onboarding_completed_at, usual_cycle_length, irregular_mode, sync_version, time_zone
         FROM tracker.profiles
         WHERE owner_id = $1
         FOR UPDATE`,
        [input.ownerId]
      );
      const existing = profileRes.rows[0];
      if (existing?.onboarding_completed_at != null) {
        return { status: 'already_completed' };
      }

      if (input.startDate !== null) {
        const exactRes = await client.query<{ exists: boolean }>(
          `SELECT EXISTS (
             SELECT 1
             FROM tracker.periods
             WHERE owner_id = $1
               AND NOT deleted
               AND starts_on = $2::date
           ) AS exists`,
          [input.ownerId, input.startDate]
        );

        if (!exactRes.rows[0]?.exists) {
          const overlap = await client.query<{ exists: boolean }>(
            `SELECT EXISTS (
               SELECT 1
               FROM tracker.periods
               WHERE owner_id = $1
                 AND NOT deleted
                 AND starts_on <= $2::date
                 AND COALESCE(ends_on, starts_on) >= $2::date
             ) AS exists`,
            [input.ownerId, input.startDate]
          );
          if (overlap.rows[0]?.exists) {
            return { status: 'overlap' };
          }

          await client.query(
            `INSERT INTO tracker.periods (id, owner_id, starts_on, ends_on, revision, deleted)
             VALUES ($1, $2, $3::date, NULL, 1, false)`,
            [randomUUID(), input.ownerId, input.startDate]
          );
        }
      }

      const timeZone = input.timeZone ?? existing?.time_zone ?? 'UTC';
      const upsertedProfile = await client.query<{ irregular_mode: boolean }>(
        `INSERT INTO tracker.profiles (
           owner_id, onboarding_completed_at, usual_cycle_length, time_zone, sync_version, updated_at
         )
         VALUES ($1, $2, $3, $4, 2, $2)
         ON CONFLICT (owner_id) DO UPDATE
         SET onboarding_completed_at = EXCLUDED.onboarding_completed_at,
             usual_cycle_length = EXCLUDED.usual_cycle_length,
             time_zone = EXCLUDED.time_zone,
             sync_version = tracker.profiles.sync_version + 1,
             updated_at = EXCLUDED.updated_at
         RETURNING irregular_mode`,
        [input.ownerId, input.now, input.usualCycleLength, timeZone]
      );

      return {
        status: 'completed',
        onboarding: {
          completed: true,
          usualCycleLength: input.usualCycleLength,
          irregularMode: upsertedProfile.rows[0]?.irregular_mode ?? false
        }
      };
    });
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

  async getOwnerForecastInputs(
    ownerId: string,
    limit: number
  ): Promise<
    { status: 'ok'; starts: LocalDate[]; usualCycleLength: number | null } | { status: 'deletion_pending' }
  > {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, ownerId)) {
        return { status: 'deletion_pending' };
      }

      const startsRes = await client.query<{ starts_on: string }>(
        `SELECT starts_on::text AS starts_on
         FROM tracker.periods
         WHERE owner_id = $1 AND NOT deleted
         ORDER BY starts_on DESC
         LIMIT $2`,
        [ownerId, limit]
      );

      const profileRes = await client.query<{ usual_cycle_length: number | null }>(
        `SELECT usual_cycle_length
         FROM tracker.profiles
         WHERE owner_id = $1`,
        [ownerId]
      );

      return {
        status: 'ok',
        starts: startsRes.rows.map((r) => r.starts_on),
        usualCycleLength: profileRes.rows[0]?.usual_cycle_length ?? null
      };
    });
  }

  async getCarePreferences(
    ownerId: string
  ): Promise<{ status: 'ok'; preferences: CarePreferences } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<{ hidden_categories: string[] }>(
        `SELECT hidden_categories
         FROM tracker.care_preferences
         WHERE owner_id = $1`,
        [ownerId]
      );

      return {
        status: 'ok',
        preferences: {
          hiddenCategories: res.rows[0]?.hidden_categories ?? []
        }
      };
    });
  }

  async updateCarePreferences(input: {
    ownerId: string;
    hiddenCategories: string[];
    now: Date;
  }): Promise<{ status: 'ok'; preferences: CarePreferences } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const normalized = Array.from(
        new Set(input.hiddenCategories.map((c) => c.trim().toLowerCase()).filter((c) => c.length > 0))
      );

      const res = await client.query<{ hidden_categories: string[] }>(
        `INSERT INTO tracker.care_preferences (owner_id, hidden_categories, updated_at)
         VALUES ($1, $2::text[], $3)
         ON CONFLICT (owner_id) DO UPDATE
         SET hidden_categories = EXCLUDED.hidden_categories,
             updated_at = EXCLUDED.updated_at
         RETURNING hidden_categories`,
        [input.ownerId, normalized, input.now]
      );

      await this.bumpSyncVersionClient(client, input.ownerId, input.now);

      return {
        status: 'ok',
        preferences: {
          hiddenCategories: res.rows[0]?.hidden_categories ?? []
        }
      };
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
        await this.bumpSyncVersionClient(client, input.ownerId);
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
      await this.bumpSyncVersionClient(client, input.ownerId);
      return { status: 'updated', period: mapPeriodRow(updated.rows[0]!) };
    });
  }

  async createShare(input: {
    ownerId: string;
    inviteDigest: Buffer;
    expiresAt: Date;
    showWindow: boolean;
    showCare: boolean;
    supportRequest: string | null;
  }): Promise<ShareCreateResult> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<ShareRow>(
        `INSERT INTO tracker.shares (owner_id, invite_digest, expires_at, show_window, show_care, support_request)
         VALUES ($1, $2, $3, $4, $5, $6)
         RETURNING id, owner_id, partner_id, expires_at, show_window, show_care, support_request, revoked_at`,
        [
          input.ownerId,
          input.inviteDigest,
          input.expiresAt,
          input.showWindow,
          input.showCare,
          input.supportRequest
        ]
      );
      await this.bumpSyncVersionClient(client, input.ownerId);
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
        `SELECT id, owner_id, partner_id, expires_at, show_window, show_care, support_request, revoked_at
         FROM tracker.shares
         WHERE owner_id = $1 AND revoked_at IS NULL
         ORDER BY expires_at DESC`,
        [ownerId]
      );
      return { status: 'ok', shares: res.rows.map(mapShareRow) };
    });
  }

  async listPartnerShares(
    partnerId: string
  ): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, partnerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<ShareRow>(
        `SELECT s.id, s.owner_id, s.partner_id, s.expires_at, s.show_window, s.show_care, s.support_request, s.revoked_at
         FROM tracker.shares s
         WHERE s.partner_id = $1
           AND s.revoked_at IS NULL
           AND NOT EXISTS (
             SELECT 1 FROM tracker.deletions d WHERE d.owner_id = s.owner_id
           )
         ORDER BY s.expires_at DESC`,
        [partnerId]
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
           RETURNING s.id, s.owner_id, s.partner_id, s.expires_at, s.show_window, s.show_care, s.support_request, s.revoked_at`,
          [input.inviteDigest, input.partnerId, input.now]
        );

        const row = res.rows[0];
        if (!row) {
          return { status: 'unavailable' };
        }
        await this.bumpSyncVersionClient(client, row.owner_id, input.now);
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
    showCare: boolean;
    supportRequest: string | null;
  }): Promise<ShareUpdateResult> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const res = await client.query<ShareRow>(
        `UPDATE tracker.shares
         SET show_window = $3,
             show_care = $4,
             support_request = $5
         WHERE id = $1 AND owner_id = $2 AND revoked_at IS NULL
         RETURNING id, owner_id, partner_id, expires_at, show_window, show_care, support_request, revoked_at`,
        [input.shareId, input.ownerId, input.showWindow, input.showCare, input.supportRequest]
      );
      const row = res.rows[0];
      if (!row) {
        return { status: 'not_found' };
      }
      await this.bumpSyncVersionClient(client, input.ownerId);
      return { status: 'updated', share: mapShareRow(row) };
    });
  }

  async revokeShare(input: {
    shareId: string;
    actingUserId: string;
    now: Date;
  }): Promise<ShareRevokeResult> {
    return this.withTransaction(async (client) => {
      const res = await client.query<{
        id: string;
        owner_id: string;
        revoked_at: Date | string;
      }>(
        `UPDATE tracker.shares
         SET revoked_at = $3
         WHERE id = $1
           AND revoked_at IS NULL
           AND (owner_id = $2 OR partner_id = $2)
         RETURNING id, owner_id, revoked_at`,
        [input.shareId, input.actingUserId, input.now]
      );

      const row = res.rows[0];
      if (!row) {
        return { status: 'not_found' };
      }
      await this.bumpSyncVersionClient(client, row.owner_id, input.now);
      return { status: 'revoked', id: row.id, revokedAt: toIsoString(row.revoked_at) };
    });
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
      let periods: Array<{ startsOn: string; endsOn: string | null }> = [];
      let usualCycleLength: number | null = null;
      let medianCycleLength: number | null = null;
      let irregularMode = false;

      if (share.show_window) {
        const periodsRes = await client.query<{ starts_on: string; ends_on: string | null }>(
          `SELECT starts_on::text AS starts_on, ends_on::text AS ends_on
           FROM tracker.periods
           WHERE owner_id = $1 AND NOT deleted
           ORDER BY starts_on DESC
           LIMIT 24`,
          [share.owner_id]
        );
        periods = periodsRes.rows.map((r) => ({
          startsOn: r.starts_on,
          endsOn: r.ends_on
        }));

        const profileRes = await client.query<{
          usual_cycle_length: number | null;
          irregular_mode: boolean;
        }>(
          `SELECT usual_cycle_length, irregular_mode
           FROM tracker.profiles
           WHERE owner_id = $1`,
          [share.owner_id]
        );
        usualCycleLength = profileRes.rows[0]?.usual_cycle_length ?? null;
        irregularMode = profileRes.rows[0]?.irregular_mode ?? false;

        const ownerForecast = computeForecast(
          periods.slice(0, FORECAST_MAX_STARTS).map((p) => p.startsOn),
          usualCycleLength
        );
        medianCycleLength =
          ownerForecast.status === 'ready' ? ownerForecast.medianIntervalDays : null;
        forecast = toPartnerForecast(ownerForecast);
      }

      return {
        status: 'ok',
        view: {
          id: share.id,
          forecast,
          supportRequest: share.support_request,
          periods,
          usualCycleLength,
          medianCycleLength,
          irregularMode
        }
      };
    });
  }

  async getSharedCare(input: {
    shareId: string;
    partnerId: string;
    now: Date;
  }): Promise<SharedCareReadResult> {
    return this.withTransaction(async (client) => {
      if (await this.isDeletionPendingClient(client, input.partnerId)) {
        return { status: 'not_found' };
      }

      const shareRes = await client.query<{
        id: string;
        owner_id: string;
        show_care: boolean;
      }>(
        `SELECT s.id, s.owner_id, s.show_care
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

      if (!share.show_care) {
        return {
          status: 'ok',
          care: { active: false, products: [] }
        };
      }

      const latestPeriodRes = await client.query<PeriodRow>(
        `SELECT id, owner_id, starts_on::text AS starts_on, ends_on::text AS ends_on, revision, deleted
         FROM tracker.periods
         WHERE owner_id = $1 AND NOT deleted
         ORDER BY starts_on DESC
         LIMIT 1`,
        [share.owner_id]
      );

      const profileRes = await client.query<{ time_zone: string }>(
        `SELECT time_zone
         FROM tracker.profiles
         WHERE owner_id = $1`,
        [share.owner_id]
      );

      const latestPeriod = latestPeriodRes.rows[0] ? mapPeriodRow(latestPeriodRes.rows[0]) : null;
      const timeZone = profileRes.rows[0]?.time_zone ?? 'UTC';

      if (!isCarePeriodActive(latestPeriod, input.now, timeZone)) {
        return {
          status: 'ok',
          care: { active: false, products: [] }
        };
      }

      const prefRes = await client.query<{ hidden_categories: string[] }>(
        `SELECT hidden_categories
         FROM tracker.care_preferences
         WHERE owner_id = $1`,
        [share.owner_id]
      );

      const productsRes = await client.query<CareProductRow>(
        `SELECT id, name, pack_size, category, url
         FROM tracker.care_products
         WHERE active
         ORDER BY sort_order ASC, id ASC`
      );

      const hiddenCategories = prefRes.rows[0]?.hidden_categories ?? [];
      const products = filterCareProducts(
        productsRes.rows.map(mapCareProductRow),
        hiddenCategories
      );

      return {
        status: 'ok',
        care: { active: true, products }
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

      const dailyLogsRes = await client.query<DailyLogRow>(
        `SELECT log_date::text AS log_date, flow, pain, mood_mask, symptom_mask,
                custom_tags, note, revision, deleted, updated_at
         FROM tracker.daily_logs
         WHERE owner_id = $1
         ORDER BY log_date DESC`,
        [ownerId]
      );

      const profileRes = await client.query<{ usual_cycle_length: number | null }>(
        `SELECT usual_cycle_length
         FROM tracker.profiles
         WHERE owner_id = $1`,
        [ownerId]
      );

      const value = await exporter({
        periods: res.rows.map(mapPeriodRow),
        dailyLogs: dailyLogsRes.rows.map(mapDailyLogRow),
        usualCycleLength: profileRes.rows[0]?.usual_cycle_length ?? null
      });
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
      await client.query('DELETE FROM tracker.daily_logs WHERE owner_id = $1', [ownerId]);
      await client.query('DELETE FROM tracker.periods WHERE owner_id = $1', [ownerId]);
      await client.query('DELETE FROM tracker.shares WHERE owner_id = $1 OR partner_id = $1', [
        ownerId
      ]);
      await client.query('DELETE FROM tracker.care_preferences WHERE owner_id = $1', [ownerId]);
      await client.query('DELETE FROM tracker.profiles WHERE owner_id = $1', [ownerId]);
      await client.query('DELETE FROM tracker.deletions WHERE owner_id = $1', [ownerId]);
    });
  }
}
