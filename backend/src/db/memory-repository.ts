import { randomUUID } from 'node:crypto';
import {
  DEFAULT_CARE_PRODUCTS,
  filterCareProducts,
  isCarePeriodActive
} from '../domain/care.js';
import {
  addDays,
  compareLocalDates,
  formatDateInTimeZone,
  rangesOverlap,
  type LocalDate
} from '../domain/date.js';
import { computeForecast, FORECAST_MAX_STARTS, toPartnerForecast } from '../domain/forecast.js';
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

interface StoredShare extends ShareRecord {
  inviteDigestHex: string;
}

interface StoredProfile {
  ownerId: string;
  onboardingCompletedAt: string | null;
  usualCycleLength: number | null;
  irregularMode: boolean;
  syncVersion: number;
  timeZone: string;
}

/**
 * In-memory implementation of TrackerRepository with per-owner async mutexes
 * for deterministic integration tests without a live Postgres server.
 */
export class InMemoryTrackerRepository implements TrackerRepository {
  private readonly periods = new Map<string, PeriodRecord>();
  private readonly dailyLogs = new Map<string, DailyLogRecord & { ownerId: string }>();
  private readonly shares = new Map<string, StoredShare>();
  private readonly deletions = new Map<string, DeletionRecord>();
  private readonly profiles = new Map<string, StoredProfile>();
  private readonly carePreferences = new Map<string, string[]>();
  private readonly careProducts: CareProduct[] = DEFAULT_CARE_PRODUCTS.map((p) => ({ ...p }));
  private readonly ownerLocks = new Map<string, Promise<void>>();

  private dailyLogKey(ownerId: string, logDate: LocalDate): string {
    return `${ownerId}:${logDate}`;
  }

  private toDailyLogRecord(stored: DailyLogRecord & { ownerId: string }): DailyLogRecord {
    return {
      logDate: stored.logDate,
      flow: stored.flow,
      pain: stored.pain,
      moodMask: stored.moodMask,
      symptomMask: stored.symptomMask,
      customTags: [...stored.customTags],
      note: stored.note,
      revision: stored.revision,
      deleted: stored.deleted,
      updatedAt: stored.updatedAt
    };
  }

  private bumpSyncVersion(ownerId: string): number {
    const existing = this.profiles.get(ownerId);
    if (existing) {
      existing.syncVersion += 1;
      return existing.syncVersion;
    }
    const created: StoredProfile = {
      ownerId,
      onboardingCompletedAt: null,
      usualCycleLength: null,
      irregularMode: false,
      syncVersion: 2,
      timeZone: 'UTC'
    };
    this.profiles.set(ownerId, created);
    return created.syncVersion;
  }

  private async withOwnerLock<T>(ownerId: string, fn: () => Promise<T>): Promise<T> {
    const previous = this.ownerLocks.get(ownerId) ?? Promise.resolve();
    let release!: () => void;
    const current = new Promise<void>((resolve) => {
      release = resolve;
    });
    const chained = previous.then(() => current);
    this.ownerLocks.set(ownerId, chained);

    await previous;
    try {
      return await fn();
    } finally {
      release();
      if (this.ownerLocks.get(ownerId) === chained) {
        this.ownerLocks.delete(ownerId);
      }
    }
  }

  async isDeletionPending(ownerId: string): Promise<boolean> {
    return this.deletions.has(ownerId);
  }

  async getOwnerSyncVersion(ownerId: string): Promise<OwnerSyncVersionResult> {
    if (this.deletions.has(ownerId)) {
      return { status: 'deletion_pending' };
    }
    return {
      status: 'ok',
      syncVersion: this.profiles.get(ownerId)?.syncVersion ?? 1
    };
  }

  async getOwnerBootstrap(
    ownerId: string,
    options?: OwnerBootstrapOptions
  ): Promise<OwnerBootstrapResult> {
    if (this.deletions.has(ownerId)) {
      return { status: 'deletion_pending' };
    }

    const profile = this.profiles.get(ownerId);
    const syncVersion = profile?.syncVersion ?? 1;
    const onboarding: OnboardingState = {
      completed: profile?.onboardingCompletedAt != null,
      usualCycleLength: profile?.usualCycleLength ?? null,
      irregularMode: profile?.irregularMode ?? false
    };
    const periods = Array.from(this.periods.values())
      .filter((p) => p.ownerId === ownerId)
      .sort((a, b) => compareLocalDates(b.startsOn, a.startsOn) || a.id.localeCompare(b.id))
      .map((p) => ({ ...p }));
    const dailyLogsSince =
      options?.dailyLogsSince ?? addDays(formatDateInTimeZone(new Date(), 'UTC'), -180);
    const dailyLogs = Array.from(this.dailyLogs.values())
      .filter((d) => d.ownerId === ownerId && compareLocalDates(d.logDate, dailyLogsSince) >= 0)
      .sort((a, b) => compareLocalDates(b.logDate, a.logDate))
      .map((d) => this.toDailyLogRecord(d));
    const starts = periods
      .filter((p) => !p.deleted)
      .slice(0, FORECAST_MAX_STARTS)
      .map((p) => p.startsOn);
    const forecast = computeForecast(starts, onboarding.usualCycleLength);
    const carePreferences: CarePreferences = {
      hiddenCategories: [...(this.carePreferences.get(ownerId) ?? [])]
    };
    const shares = Array.from(this.shares.values())
      .filter((s) => s.ownerId === ownerId && s.revokedAt === null)
      .sort((a, b) => a.expiresAt.localeCompare(b.expiresAt))
      .map((s) => ({
        id: s.id,
        ownerId: s.ownerId,
        partnerId: s.partnerId,
        expiresAt: s.expiresAt,
        showWindow: s.showWindow,
        showCare: s.showCare,
        supportRequest: s.supportRequest,
        revokedAt: s.revokedAt
      }));

    return {
      status: 'ok',
      data: {
        syncVersion,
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
    return this.withOwnerLock(input.ownerId, async () => {
      if (this.deletions.has(input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const existing = this.profiles.get(input.ownerId);
      const nextSyncVersion = (existing?.syncVersion ?? 1) + 1;
      const updated: StoredProfile = {
        ownerId: input.ownerId,
        onboardingCompletedAt: existing?.onboardingCompletedAt ?? null,
        usualCycleLength:
          input.usualCycleLength !== undefined
            ? input.usualCycleLength
            : (existing?.usualCycleLength ?? null),
        irregularMode:
          input.irregularMode !== undefined
            ? input.irregularMode
            : (existing?.irregularMode ?? false),
        syncVersion: nextSyncVersion,
        timeZone: input.timeZone ?? existing?.timeZone ?? 'UTC'
      };
      this.profiles.set(input.ownerId, updated);

      return {
        status: 'ok',
        onboarding: {
          completed: updated.onboardingCompletedAt != null,
          usualCycleLength: updated.usualCycleLength,
          irregularMode: updated.irregularMode
        },
        syncVersion: updated.syncVersion
      };
    });
  }

  async listOwnerDailyLogs(
    ownerId: string,
    range: { from: LocalDate; to: LocalDate }
  ): Promise<{ status: 'ok'; dailyLogs: DailyLogRecord[] } | { status: 'deletion_pending' }> {
    if (this.deletions.has(ownerId)) {
      return { status: 'deletion_pending' };
    }

    const items = Array.from(this.dailyLogs.values())
      .filter(
        (d) =>
          d.ownerId === ownerId &&
          compareLocalDates(d.logDate, range.from) >= 0 &&
          compareLocalDates(d.logDate, range.to) <= 0
      )
      .sort((a, b) => compareLocalDates(b.logDate, a.logDate))
      .map((d) => this.toDailyLogRecord(d));

    return { status: 'ok', dailyLogs: items };
  }

  async upsertDailyLog(input: DailyLogUpsertInput): Promise<DailyLogUpsertResult> {
    return this.withOwnerLock(input.ownerId, async () => {
      if (this.deletions.has(input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const key = this.dailyLogKey(input.ownerId, input.logDate);
      const existing = this.dailyLogs.get(key);

      if (!existing) {
        if (input.expectedRevision !== 0) {
          return { status: 'conflict', current: null };
        }

        const created: DailyLogRecord & { ownerId: string } = {
          ownerId: input.ownerId,
          logDate: input.logDate,
          flow: input.flow,
          pain: input.pain,
          moodMask: input.moodMask,
          symptomMask: input.symptomMask,
          customTags: [...input.customTags],
          note: input.note,
          revision: 1,
          deleted: input.deleted,
          updatedAt: input.now.toISOString()
        };
        this.dailyLogs.set(key, created);
        const syncVersion = this.bumpSyncVersion(input.ownerId);
        return { status: 'created', dailyLog: this.toDailyLogRecord(created), syncVersion };
      }

      if (existing.revision !== input.expectedRevision) {
        return { status: 'conflict', current: this.toDailyLogRecord(existing) };
      }

      const updated: DailyLogRecord & { ownerId: string } = {
        ...existing,
        flow: input.flow,
        pain: input.pain,
        moodMask: input.moodMask,
        symptomMask: input.symptomMask,
        customTags: [...input.customTags],
        note: input.note,
        deleted: input.deleted,
        revision: existing.revision + 1,
        updatedAt: input.now.toISOString()
      };
      this.dailyLogs.set(key, updated);
      const syncVersion = this.bumpSyncVersion(input.ownerId);
      return { status: 'updated', dailyLog: this.toDailyLogRecord(updated), syncVersion };
    });
  }

  async getOnboarding(
    ownerId: string
  ): Promise<{ status: 'ok'; onboarding: OnboardingState } | { status: 'deletion_pending' }> {
    if (this.deletions.has(ownerId)) {
      return { status: 'deletion_pending' };
    }

    const profile = this.profiles.get(ownerId);
    return {
      status: 'ok',
      onboarding: {
        completed: profile?.onboardingCompletedAt != null,
        usualCycleLength: profile?.usualCycleLength ?? null,
        irregularMode: profile?.irregularMode ?? false
      }
    };
  }

  async completeOnboarding(input: {
    ownerId: string;
    usualCycleLength: number | null;
    startDate: LocalDate | null;
    timeZone?: string | undefined;
    now: Date;
  }): Promise<OnboardingCompleteResult> {
    return this.withOwnerLock(input.ownerId, async () => {
      if (this.deletions.has(input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const existingProfile = this.profiles.get(input.ownerId);
      if (existingProfile?.onboardingCompletedAt != null) {
        return { status: 'already_completed' };
      }

      if (input.startDate !== null) {
        const exactExisting = Array.from(this.periods.values()).some(
          (p) => p.ownerId === input.ownerId && !p.deleted && p.startsOn === input.startDate
        );
        if (!exactExisting) {
          if (this.hasOverlap(input.ownerId, null, input.startDate, null)) {
            return { status: 'overlap' };
          }
          const created: PeriodRecord = {
            id: randomUUID(),
            ownerId: input.ownerId,
            startsOn: input.startDate,
            endsOn: null,
            revision: 1,
            deleted: false
          };
          this.periods.set(created.id, created);
        }
      }

      const updatedProfile: StoredProfile = {
        ownerId: input.ownerId,
        onboardingCompletedAt: input.now.toISOString(),
        usualCycleLength: input.usualCycleLength,
        irregularMode: existingProfile?.irregularMode ?? false,
        syncVersion: (existingProfile?.syncVersion ?? 1) + 1,
        timeZone: input.timeZone ?? existingProfile?.timeZone ?? 'UTC'
      };
      this.profiles.set(input.ownerId, updatedProfile);

      return {
        status: 'completed',
        onboarding: {
          completed: true,
          usualCycleLength: updatedProfile.usualCycleLength,
          irregularMode: updatedProfile.irregularMode
        }
      };
    });
  }

  async listOwnerPeriods(
    ownerId: string
  ): Promise<{ status: 'ok'; periods: PeriodRecord[] } | { status: 'deletion_pending' }> {
    if (this.deletions.has(ownerId)) {
      return { status: 'deletion_pending' };
    }

    const items = Array.from(this.periods.values())
      .filter((p) => p.ownerId === ownerId)
      .sort((a, b) => {
        const cmp = compareLocalDates(b.startsOn, a.startsOn);
        return cmp !== 0 ? cmp : a.id.localeCompare(b.id);
      })
      .map((p) => ({ ...p }));

    return { status: 'ok', periods: items };
  }

  async listOwnerActiveStarts(
    ownerId: string,
    limit: number
  ): Promise<{ status: 'ok'; starts: LocalDate[] } | { status: 'deletion_pending' }> {
    if (this.deletions.has(ownerId)) {
      return { status: 'deletion_pending' };
    }

    const starts = Array.from(this.periods.values())
      .filter((p) => p.ownerId === ownerId && !p.deleted)
      .map((p) => p.startsOn)
      .sort((a, b) => compareLocalDates(b, a))
      .slice(0, limit);

    return { status: 'ok', starts };
  }

  async getOwnerForecastInputs(
    ownerId: string,
    limit: number
  ): Promise<
    { status: 'ok'; starts: LocalDate[]; usualCycleLength: number | null } | { status: 'deletion_pending' }
  > {
    const startsResult = await this.listOwnerActiveStarts(ownerId, limit);
    if (startsResult.status === 'deletion_pending') {
      return startsResult;
    }

    const profile = this.profiles.get(ownerId);
    return {
      status: 'ok',
      starts: startsResult.starts,
      usualCycleLength: profile?.usualCycleLength ?? null
    };
  }

  async getCarePreferences(
    ownerId: string
  ): Promise<{ status: 'ok'; preferences: CarePreferences } | { status: 'deletion_pending' }> {
    if (this.deletions.has(ownerId)) {
      return { status: 'deletion_pending' };
    }

    const hiddenCategories = this.carePreferences.get(ownerId) ?? [];
    return {
      status: 'ok',
      preferences: { hiddenCategories: [...hiddenCategories] }
    };
  }

  async updateCarePreferences(input: {
    ownerId: string;
    hiddenCategories: string[];
    now: Date;
  }): Promise<{ status: 'ok'; preferences: CarePreferences } | { status: 'deletion_pending' }> {
    if (this.deletions.has(input.ownerId)) {
      return { status: 'deletion_pending' };
    }

    const normalized = Array.from(
      new Set(input.hiddenCategories.map((c) => c.trim().toLowerCase()).filter((c) => c.length > 0))
    );
    this.carePreferences.set(input.ownerId, normalized);
    this.bumpSyncVersion(input.ownerId);
    return {
      status: 'ok',
      preferences: { hiddenCategories: [...normalized] }
    };
  }

  async upsertPeriod(input: PeriodUpsertInput): Promise<PeriodUpsertResult> {
    return this.withOwnerLock(input.ownerId, async () => {
      if (this.deletions.has(input.ownerId)) {
        return { status: 'deletion_pending' };
      }

      const existing = this.periods.get(input.id);
      if (existing && existing.ownerId !== input.ownerId) {
        return { status: 'conflict', current: null };
      }

      if (!existing) {
        if (input.expectedRevision !== 0) {
          return { status: 'conflict', current: null };
        }

        if (!input.deleted && this.hasOverlap(input.ownerId, null, input.startsOn, input.endsOn)) {
          return { status: 'overlap' };
        }

        const created: PeriodRecord = {
          id: input.id,
          ownerId: input.ownerId,
          startsOn: input.startsOn,
          endsOn: input.endsOn,
          revision: 1,
          deleted: input.deleted
        };
        this.periods.set(created.id, created);
        this.bumpSyncVersion(input.ownerId);
        return { status: 'created', period: { ...created } };
      }

      if (existing.revision !== input.expectedRevision) {
        return { status: 'conflict', current: { ...existing } };
      }

      if (
        !input.deleted &&
        this.hasOverlap(input.ownerId, input.id, input.startsOn, input.endsOn)
      ) {
        return { status: 'overlap' };
      }

      const updated: PeriodRecord = {
        ...existing,
        startsOn: input.startsOn,
        endsOn: input.endsOn,
        deleted: input.deleted,
        revision: existing.revision + 1
      };
      this.periods.set(updated.id, updated);
      this.bumpSyncVersion(input.ownerId);
      return { status: 'updated', period: { ...updated } };
    });
  }

  private hasOverlap(
    ownerId: string,
    excludeId: string | null,
    startsOn: LocalDate,
    endsOn: LocalDate | null
  ): boolean {
    for (const period of this.periods.values()) {
      if (period.ownerId !== ownerId || period.deleted || period.id === excludeId) {
        continue;
      }
      if (rangesOverlap(period.startsOn, period.endsOn, startsOn, endsOn)) {
        return true;
      }
    }
    return false;
  }

  async createShare(input: {
    ownerId: string;
    inviteDigest: Buffer;
    expiresAt: Date;
    showWindow: boolean;
    showCare: boolean;
    supportRequest: string | null;
  }): Promise<ShareCreateResult> {
    if (this.deletions.has(input.ownerId)) {
      return { status: 'deletion_pending' };
    }

    const stored: StoredShare = {
      id: randomUUID(),
      ownerId: input.ownerId,
      partnerId: null,
      inviteDigestHex: input.inviteDigest.toString('hex'),
      expiresAt: input.expiresAt.toISOString(),
      showWindow: input.showWindow,
      showCare: input.showCare,
      supportRequest: input.supportRequest,
      revokedAt: null
    };
    this.shares.set(stored.id, stored);
    this.bumpSyncVersion(input.ownerId);
    return { status: 'created', share: this.stripDigest(stored) };
  }

  async listOwnerShares(
    ownerId: string
  ): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }> {
    if (this.deletions.has(ownerId)) {
      return { status: 'deletion_pending' };
    }

    const list = Array.from(this.shares.values())
      .filter((s) => s.ownerId === ownerId && s.revokedAt === null)
      .sort((a, b) => b.expiresAt.localeCompare(a.expiresAt))
      .map((s) => this.stripDigest(s));

    return { status: 'ok', shares: list };
  }

  async listPartnerShares(
    partnerId: string
  ): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }> {
    if (this.deletions.has(partnerId)) {
      return { status: 'deletion_pending' };
    }

    const list = Array.from(this.shares.values())
      .filter(
        (s) =>
          s.partnerId === partnerId &&
          s.revokedAt === null &&
          !this.deletions.has(s.ownerId)
      )
      .sort((a, b) => b.expiresAt.localeCompare(a.expiresAt))
      .map((s) => this.stripDigest(s));

    return { status: 'ok', shares: list };
  }

  async redeemShare(input: {
    partnerId: string;
    inviteDigest: Buffer;
    now: Date;
  }): Promise<ShareRedeemResult> {
    if (this.deletions.has(input.partnerId)) {
      return { status: 'deletion_pending' };
    }

    const digestHex = input.inviteDigest.toString('hex');
    const target = Array.from(this.shares.values()).find((s) => s.inviteDigestHex === digestHex);

    if (
      !target ||
      target.partnerId !== null ||
      target.revokedAt !== null ||
      new Date(target.expiresAt).getTime() <= input.now.getTime() ||
      target.ownerId === input.partnerId ||
      this.deletions.has(target.ownerId)
    ) {
      return { status: 'unavailable' };
    }

    const duplicateActive = Array.from(this.shares.values()).some(
      (s) =>
        s.ownerId === target.ownerId &&
        s.partnerId === input.partnerId &&
        s.revokedAt === null
    );
    if (duplicateActive) {
      return { status: 'already_connected' };
    }

    target.partnerId = input.partnerId;
    this.bumpSyncVersion(target.ownerId);
    return { status: 'redeemed', share: this.stripDigest(target) };
  }

  async updateShare(input: {
    shareId: string;
    ownerId: string;
    showWindow: boolean;
    showCare: boolean;
    supportRequest: string | null;
  }): Promise<ShareUpdateResult> {
    if (this.deletions.has(input.ownerId)) {
      return { status: 'deletion_pending' };
    }

    const share = this.shares.get(input.shareId);
    if (!share || share.ownerId !== input.ownerId || share.revokedAt !== null) {
      return { status: 'not_found' };
    }

    share.showWindow = input.showWindow;
    share.showCare = input.showCare;
    share.supportRequest = input.supportRequest;
    this.bumpSyncVersion(input.ownerId);
    return { status: 'updated', share: this.stripDigest(share) };
  }

  async revokeShare(input: {
    shareId: string;
    actingUserId: string;
    now: Date;
  }): Promise<ShareRevokeResult> {
    const share = this.shares.get(input.shareId);
    if (
      !share ||
      share.revokedAt !== null ||
      (share.ownerId !== input.actingUserId && share.partnerId !== input.actingUserId)
    ) {
      return { status: 'not_found' };
    }

    share.revokedAt = input.now.toISOString();
    this.bumpSyncVersion(share.ownerId);
    return { status: 'revoked', id: share.id, revokedAt: share.revokedAt };
  }

  async getSharedView(input: {
    shareId: string;
    partnerId: string;
  }): Promise<SharedReadResult> {
    if (this.deletions.has(input.partnerId)) {
      return { status: 'not_found' };
    }

    const share = this.shares.get(input.shareId);
    if (
      !share ||
      share.partnerId !== input.partnerId ||
      share.revokedAt !== null ||
      this.deletions.has(share.ownerId)
    ) {
      return { status: 'not_found' };
    }

    let forecast = null;
    let periods: Array<{ startsOn: LocalDate; endsOn: LocalDate | null }> = [];
    let usualCycleLength: number | null = null;
    let medianCycleLength: number | null = null;
    let irregularMode = false;

    if (share.showWindow) {
      const activePeriods = Array.from(this.periods.values())
        .filter((p) => p.ownerId === share.ownerId && !p.deleted)
        .sort((a, b) => compareLocalDates(b.startsOn, a.startsOn));

      periods = activePeriods.slice(0, 24).map((p) => ({
        startsOn: p.startsOn,
        endsOn: p.endsOn
      }));

      const starts = activePeriods.slice(0, FORECAST_MAX_STARTS).map((p) => p.startsOn);
      const profile = this.profiles.get(share.ownerId);
      usualCycleLength = profile?.usualCycleLength ?? null;
      irregularMode = profile?.irregularMode ?? false;

      const ownerForecast = computeForecast(starts, usualCycleLength);
      medianCycleLength =
        ownerForecast.status === 'ready' ? ownerForecast.medianIntervalDays : null;
      forecast = toPartnerForecast(ownerForecast);
    }

    return {
      status: 'ok',
      view: {
        id: share.id,
        forecast,
        supportRequest: share.supportRequest,
        periods,
        usualCycleLength,
        medianCycleLength,
        irregularMode
      }
    };
  }

  async getSharedCare(input: {
    shareId: string;
    partnerId: string;
    now: Date;
  }): Promise<SharedCareReadResult> {
    if (this.deletions.has(input.partnerId)) {
      return { status: 'not_found' };
    }

    const share = this.shares.get(input.shareId);
    if (
      !share ||
      share.partnerId !== input.partnerId ||
      share.revokedAt !== null ||
      this.deletions.has(share.ownerId)
    ) {
      return { status: 'not_found' };
    }

    if (!share.showCare) {
      return {
        status: 'ok',
        care: { active: false, products: [] }
      };
    }

    const latestPeriod =
      Array.from(this.periods.values())
        .filter((p) => p.ownerId === share.ownerId && !p.deleted)
        .sort((a, b) => compareLocalDates(b.startsOn, a.startsOn))[0] ?? null;

    const timeZone = this.profiles.get(share.ownerId)?.timeZone ?? 'UTC';
    if (!isCarePeriodActive(latestPeriod, input.now, timeZone)) {
      return {
        status: 'ok',
        care: { active: false, products: [] }
      };
    }

    const hiddenCategories = this.carePreferences.get(share.ownerId) ?? [];
    const products = filterCareProducts(this.careProducts, hiddenCategories);

    return {
      status: 'ok',
      care: { active: true, products }
    };
  }

  async runOwnerExport<T>(
    ownerId: string,
    exporter: (snapshot: OwnerExportSnapshot) => Promise<T>
  ): Promise<{ status: 'ok'; value: T } | { status: 'deletion_pending' }> {
    return this.withOwnerLock(ownerId, async () => {
      if (this.deletions.has(ownerId)) {
        return { status: 'deletion_pending' };
      }

      const periods = Array.from(this.periods.values())
        .filter((p) => p.ownerId === ownerId)
        .sort((a, b) => {
          const cmp = compareLocalDates(b.startsOn, a.startsOn);
          return cmp !== 0 ? cmp : a.id.localeCompare(b.id);
        })
        .map((p) => ({ ...p }));

      const dailyLogs = Array.from(this.dailyLogs.values())
        .filter((d) => d.ownerId === ownerId)
        .sort((a, b) => compareLocalDates(b.logDate, a.logDate))
        .map((d) => this.toDailyLogRecord(d));

      const usualCycleLength = this.profiles.get(ownerId)?.usualCycleLength ?? null;
      const value = await exporter({ periods, dailyLogs, usualCycleLength });
      return { status: 'ok', value };
    });
  }

  async markAccountDeletionPending(ownerId: string, now: Date): Promise<DeletionRecord> {
    return this.withOwnerLock(ownerId, async () => {
      const existing = this.deletions.get(ownerId);
      if (existing) {
        return { ...existing };
      }
      const record: DeletionRecord = {
        ownerId,
        requestedAt: now.toISOString()
      };
      this.deletions.set(ownerId, record);
      return { ...record };
    });
  }

  async listPendingDeletions(limit = 100): Promise<DeletionRecord[]> {
    return Array.from(this.deletions.values())
      .sort((a, b) => a.requestedAt.localeCompare(b.requestedAt))
      .slice(0, limit)
      .map((d) => ({ ...d }));
  }

  async completeAccountDeletionCleanup(ownerId: string): Promise<void> {
    for (const [id, period] of this.periods) {
      if (period.ownerId === ownerId) {
        this.periods.delete(id);
      }
    }
    for (const [key, log] of this.dailyLogs) {
      if (log.ownerId === ownerId) {
        this.dailyLogs.delete(key);
      }
    }
    for (const [id, share] of this.shares) {
      if (share.ownerId === ownerId || share.partnerId === ownerId) {
        this.shares.delete(id);
      }
    }
    this.profiles.delete(ownerId);
    this.carePreferences.delete(ownerId);
    this.deletions.delete(ownerId);
  }

  private stripDigest(share: StoredShare): ShareRecord {
    return {
      id: share.id,
      ownerId: share.ownerId,
      partnerId: share.partnerId,
      expiresAt: share.expiresAt,
      showWindow: share.showWindow,
      showCare: share.showCare,
      supportRequest: share.supportRequest,
      revokedAt: share.revokedAt
    };
  }
}
