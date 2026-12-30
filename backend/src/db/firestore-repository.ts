import { randomUUID } from 'node:crypto';
import type {
  CollectionReference,
  DocumentReference,
  Firestore
} from 'firebase-admin/firestore';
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

interface StoredDailyLog extends DailyLogRecord {
  ownerId: string;
}

interface StoredCarePreferences {
  ownerId: string;
  hiddenCategories: string[];
  updatedAt: string;
}

/**
 * Firestore-backed implementation of TrackerRepository using prefixed collections
 * so Lunara data stays isolated inside a shared Firebase project.
 */
export class FirestoreTrackerRepository implements TrackerRepository {
  private readonly db: Firestore;
  private readonly prefix: string;
  private readonly careProducts: CareProduct[] = DEFAULT_CARE_PRODUCTS.map((p) => ({ ...p }));

  constructor(db: Firestore, collectionPrefix = 'lunara_') {
    this.db = db;
    this.prefix = collectionPrefix;
  }

  private profilesCol(): CollectionReference<StoredProfile> {
    return this.db.collection(`${this.prefix}profiles`) as CollectionReference<StoredProfile>;
  }

  private periodsCol(): CollectionReference<PeriodRecord> {
    return this.db.collection(`${this.prefix}periods`) as CollectionReference<PeriodRecord>;
  }

  private dailyLogsCol(): CollectionReference<StoredDailyLog> {
    return this.db.collection(`${this.prefix}daily_logs`) as CollectionReference<StoredDailyLog>;
  }

  private carePreferencesCol(): CollectionReference<StoredCarePreferences> {
    return this.db.collection(
      `${this.prefix}care_preferences`
    ) as CollectionReference<StoredCarePreferences>;
  }

  private sharesCol(): CollectionReference<StoredShare> {
    return this.db.collection(`${this.prefix}shares`) as CollectionReference<StoredShare>;
  }

  private deletionsCol(): CollectionReference<DeletionRecord> {
    return this.db.collection(`${this.prefix}deletions`) as CollectionReference<DeletionRecord>;
  }

  private dailyLogDocId(ownerId: string, logDate: LocalDate): string {
    return `${ownerId}_${logDate}`;
  }

  private toDailyLogRecord(stored: StoredDailyLog): DailyLogRecord {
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

  private nextProfileForSyncBump(ownerId: string, existing?: StoredProfile): StoredProfile {
    if (existing) {
      return {
        ...existing,
        syncVersion: existing.syncVersion + 1
      };
    }
    return {
      ownerId,
      onboardingCompletedAt: null,
      usualCycleLength: null,
      irregularMode: false,
      syncVersion: 2,
      timeZone: 'UTC'
    };
  }

  private hasOverlap(
    periods: PeriodRecord[],
    excludeId: string | null,
    startsOn: LocalDate,
    endsOn: LocalDate | null
  ): boolean {
    for (const period of periods) {
      if (period.deleted || period.id === excludeId) {
        continue;
      }
      if (rangesOverlap(period.startsOn, period.endsOn, startsOn, endsOn)) {
        return true;
      }
    }
    return false;
  }

  async isDeletionPending(ownerId: string): Promise<boolean> {
    const snap = await this.deletionsCol().doc(ownerId).get();
    return snap.exists;
  }

  async getOwnerSyncVersion(ownerId: string): Promise<OwnerSyncVersionResult> {
    const [deletionSnap, profileSnap] = await Promise.all([
      this.deletionsCol().doc(ownerId).get(),
      this.profilesCol().doc(ownerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    return {
      status: 'ok',
      syncVersion: profileSnap.data()?.syncVersion ?? 1
    };
  }

  async getOwnerBootstrap(
    ownerId: string,
    options?: OwnerBootstrapOptions
  ): Promise<OwnerBootstrapResult> {
    const [deletionSnap, profileSnap, periodsSnap, logsSnap, careSnap, sharesSnap] =
      await Promise.all([
        this.deletionsCol().doc(ownerId).get(),
        this.profilesCol().doc(ownerId).get(),
        this.periodsCol().where('ownerId', '==', ownerId).get(),
        this.dailyLogsCol().where('ownerId', '==', ownerId).get(),
        this.carePreferencesCol().doc(ownerId).get(),
        this.sharesCol().where('ownerId', '==', ownerId).get()
      ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const profile = profileSnap.data();
    const syncVersion = profile?.syncVersion ?? 1;
    const onboarding: OnboardingState = {
      completed: profile?.onboardingCompletedAt != null,
      usualCycleLength: profile?.usualCycleLength ?? null,
      irregularMode: profile?.irregularMode ?? false
    };

    const periods = periodsSnap.docs
      .map((doc) => ({ ...doc.data() }))
      .sort((a, b) => compareLocalDates(b.startsOn, a.startsOn) || a.id.localeCompare(b.id));

    const dailyLogsSince =
      options?.dailyLogsSince ?? addDays(formatDateInTimeZone(new Date(), 'UTC'), -180);

    const dailyLogs = logsSnap.docs
      .map((doc) => doc.data())
      .filter((d) => compareLocalDates(d.logDate, dailyLogsSince) >= 0)
      .sort((a, b) => compareLocalDates(b.logDate, a.logDate))
      .map((d) => this.toDailyLogRecord(d));

    const starts = periods
      .filter((p) => !p.deleted)
      .slice(0, FORECAST_MAX_STARTS)
      .map((p) => p.startsOn);

    const forecast = computeForecast(starts, onboarding.usualCycleLength);
    const carePreferences: CarePreferences = {
      hiddenCategories: [...(careSnap.data()?.hiddenCategories ?? [])]
    };

    const shares = sharesSnap.docs
      .map((doc) => doc.data())
      .filter((s) => s.revokedAt === null)
      .sort((a, b) => a.expiresAt.localeCompare(b.expiresAt))
      .map((s) => this.stripDigest(s));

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
    const deletionRef = this.deletionsCol().doc(input.ownerId);
    const profileRef = this.profilesCol().doc(input.ownerId);

    return this.db.runTransaction(async (tx) => {
      const [deletionSnap, profileSnap] = await Promise.all([
        tx.get(deletionRef),
        tx.get(profileRef)
      ]);

      if (deletionSnap.exists) {
        return { status: 'deletion_pending' };
      }

      const existing = profileSnap.data();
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
        syncVersion: (existing?.syncVersion ?? 1) + 1,
        timeZone: input.timeZone ?? existing?.timeZone ?? 'UTC'
      };

      tx.set(profileRef, updated);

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
    const [deletionSnap, logsSnap] = await Promise.all([
      this.deletionsCol().doc(ownerId).get(),
      this.dailyLogsCol().where('ownerId', '==', ownerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const items = logsSnap.docs
      .map((doc) => doc.data())
      .filter(
        (d) =>
          compareLocalDates(d.logDate, range.from) >= 0 &&
          compareLocalDates(d.logDate, range.to) <= 0
      )
      .sort((a, b) => compareLocalDates(b.logDate, a.logDate))
      .map((d) => this.toDailyLogRecord(d));

    return { status: 'ok', dailyLogs: items };
  }

  async upsertDailyLog(input: DailyLogUpsertInput): Promise<DailyLogUpsertResult> {
    const deletionRef = this.deletionsCol().doc(input.ownerId);
    const logRef = this.dailyLogsCol().doc(this.dailyLogDocId(input.ownerId, input.logDate));
    const profileRef = this.profilesCol().doc(input.ownerId);

    return this.db.runTransaction(async (tx) => {
      const [deletionSnap, logSnap, profileSnap] = await Promise.all([
        tx.get(deletionRef),
        tx.get(logRef),
        tx.get(profileRef)
      ]);

      if (deletionSnap.exists) {
        return { status: 'deletion_pending' };
      }

      const existing = logSnap.data();

      if (!existing) {
        if (input.expectedRevision !== 0) {
          return { status: 'conflict', current: null };
        }

        const created: StoredDailyLog = {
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
        const nextProfile = this.nextProfileForSyncBump(input.ownerId, profileSnap.data());
        tx.set(logRef, created);
        tx.set(profileRef, nextProfile);

        return {
          status: 'created',
          dailyLog: this.toDailyLogRecord(created),
          syncVersion: nextProfile.syncVersion
        };
      }

      if (existing.revision !== input.expectedRevision) {
        return { status: 'conflict', current: this.toDailyLogRecord(existing) };
      }

      const updated: StoredDailyLog = {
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
      const nextProfile = this.nextProfileForSyncBump(input.ownerId, profileSnap.data());
      tx.set(logRef, updated);
      tx.set(profileRef, nextProfile);

      return {
        status: 'updated',
        dailyLog: this.toDailyLogRecord(updated),
        syncVersion: nextProfile.syncVersion
      };
    });
  }

  async getOnboarding(
    ownerId: string
  ): Promise<{ status: 'ok'; onboarding: OnboardingState } | { status: 'deletion_pending' }> {
    const [deletionSnap, profileSnap] = await Promise.all([
      this.deletionsCol().doc(ownerId).get(),
      this.profilesCol().doc(ownerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const profile = profileSnap.data();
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
    const deletionRef = this.deletionsCol().doc(input.ownerId);
    const profileRef = this.profilesCol().doc(input.ownerId);

    return this.db.runTransaction(async (tx) => {
      const [deletionSnap, profileSnap, periodsSnap] = await Promise.all([
        tx.get(deletionRef),
        tx.get(profileRef),
        tx.get(this.periodsCol().where('ownerId', '==', input.ownerId))
      ]);

      if (deletionSnap.exists) {
        return { status: 'deletion_pending' };
      }

      const existingProfile = profileSnap.data();
      if (existingProfile?.onboardingCompletedAt != null) {
        return { status: 'already_completed' };
      }

      if (input.startDate !== null) {
        const ownerPeriods = periodsSnap.docs.map((doc) => doc.data());
        const exactExisting = ownerPeriods.some(
          (p) => !p.deleted && p.startsOn === input.startDate
        );
        if (!exactExisting) {
          if (this.hasOverlap(ownerPeriods, null, input.startDate, null)) {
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
          tx.set(this.periodsCol().doc(created.id), created);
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
      tx.set(profileRef, updatedProfile);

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
    const [deletionSnap, periodsSnap] = await Promise.all([
      this.deletionsCol().doc(ownerId).get(),
      this.periodsCol().where('ownerId', '==', ownerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const items = periodsSnap.docs
      .map((doc) => ({ ...doc.data() }))
      .sort((a, b) => {
        const cmp = compareLocalDates(b.startsOn, a.startsOn);
        return cmp !== 0 ? cmp : a.id.localeCompare(b.id);
      });

    return { status: 'ok', periods: items };
  }

  async listOwnerActiveStarts(
    ownerId: string,
    limit: number
  ): Promise<{ status: 'ok'; starts: LocalDate[] } | { status: 'deletion_pending' }> {
    const [deletionSnap, periodsSnap] = await Promise.all([
      this.deletionsCol().doc(ownerId).get(),
      this.periodsCol().where('ownerId', '==', ownerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const starts = periodsSnap.docs
      .map((doc) => doc.data())
      .filter((p) => !p.deleted)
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
    const [startsResult, profileSnap] = await Promise.all([
      this.listOwnerActiveStarts(ownerId, limit),
      this.profilesCol().doc(ownerId).get()
    ]);

    if (startsResult.status === 'deletion_pending') {
      return startsResult;
    }

    return {
      status: 'ok',
      starts: startsResult.starts,
      usualCycleLength: profileSnap.data()?.usualCycleLength ?? null
    };
  }

  async upsertPeriod(input: PeriodUpsertInput): Promise<PeriodUpsertResult> {
    const deletionRef = this.deletionsCol().doc(input.ownerId);
    const periodRef = this.periodsCol().doc(input.id);
    const profileRef = this.profilesCol().doc(input.ownerId);

    return this.db.runTransaction(async (tx) => {
      const [deletionSnap, periodSnap, ownerPeriodsSnap, profileSnap] = await Promise.all([
        tx.get(deletionRef),
        tx.get(periodRef),
        tx.get(this.periodsCol().where('ownerId', '==', input.ownerId)),
        tx.get(profileRef)
      ]);

      if (deletionSnap.exists) {
        return { status: 'deletion_pending' };
      }

      const existing = periodSnap.data();
      if (existing && existing.ownerId !== input.ownerId) {
        return { status: 'conflict', current: null };
      }

      const ownerPeriods = ownerPeriodsSnap.docs.map((doc) => doc.data());

      if (!existing) {
        if (input.expectedRevision !== 0) {
          return { status: 'conflict', current: null };
        }

        if (!input.deleted && this.hasOverlap(ownerPeriods, null, input.startsOn, input.endsOn)) {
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
        const nextProfile = this.nextProfileForSyncBump(input.ownerId, profileSnap.data());
        tx.set(periodRef, created);
        tx.set(profileRef, nextProfile);

        return { status: 'created', period: { ...created } };
      }

      if (existing.revision !== input.expectedRevision) {
        return { status: 'conflict', current: { ...existing } };
      }

      if (!input.deleted && this.hasOverlap(ownerPeriods, input.id, input.startsOn, input.endsOn)) {
        return { status: 'overlap' };
      }

      const updated: PeriodRecord = {
        ...existing,
        startsOn: input.startsOn,
        endsOn: input.endsOn,
        deleted: input.deleted,
        revision: existing.revision + 1
      };
      const nextProfile = this.nextProfileForSyncBump(input.ownerId, profileSnap.data());
      tx.set(periodRef, updated);
      tx.set(profileRef, nextProfile);

      return { status: 'updated', period: { ...updated } };
    });
  }

  async getCarePreferences(
    ownerId: string
  ): Promise<{ status: 'ok'; preferences: CarePreferences } | { status: 'deletion_pending' }> {
    const [deletionSnap, careSnap] = await Promise.all([
      this.deletionsCol().doc(ownerId).get(),
      this.carePreferencesCol().doc(ownerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    return {
      status: 'ok',
      preferences: { hiddenCategories: [...(careSnap.data()?.hiddenCategories ?? [])] }
    };
  }

  async updateCarePreferences(input: {
    ownerId: string;
    hiddenCategories: string[];
    now: Date;
  }): Promise<{ status: 'ok'; preferences: CarePreferences } | { status: 'deletion_pending' }> {
    const deletionRef = this.deletionsCol().doc(input.ownerId);
    const careRef = this.carePreferencesCol().doc(input.ownerId);
    const profileRef = this.profilesCol().doc(input.ownerId);

    const normalized = Array.from(
      new Set(
        input.hiddenCategories.map((c) => c.trim().toLowerCase()).filter((c) => c.length > 0)
      )
    );

    return this.db.runTransaction(async (tx) => {
      const [deletionSnap, profileSnap] = await Promise.all([
        tx.get(deletionRef),
        tx.get(profileRef)
      ]);

      if (deletionSnap.exists) {
        return { status: 'deletion_pending' };
      }

      const nextProfile = this.nextProfileForSyncBump(input.ownerId, profileSnap.data());
      tx.set(careRef, {
        ownerId: input.ownerId,
        hiddenCategories: normalized,
        updatedAt: input.now.toISOString()
      });
      tx.set(profileRef, nextProfile);

      return {
        status: 'ok',
        preferences: { hiddenCategories: [...normalized] }
      };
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
    const deletionRef = this.deletionsCol().doc(input.ownerId);
    const profileRef = this.profilesCol().doc(input.ownerId);
    const shareId = randomUUID();
    const shareRef = this.sharesCol().doc(shareId);

    return this.db.runTransaction(async (tx) => {
      const [deletionSnap, profileSnap] = await Promise.all([
        tx.get(deletionRef),
        tx.get(profileRef)
      ]);

      if (deletionSnap.exists) {
        return { status: 'deletion_pending' };
      }

      const stored: StoredShare = {
        id: shareId,
        ownerId: input.ownerId,
        partnerId: null,
        inviteDigestHex: input.inviteDigest.toString('hex'),
        expiresAt: input.expiresAt.toISOString(),
        showWindow: input.showWindow,
        showCare: input.showCare,
        supportRequest: input.supportRequest,
        revokedAt: null
      };
      const nextProfile = this.nextProfileForSyncBump(input.ownerId, profileSnap.data());
      tx.set(shareRef, stored);
      tx.set(profileRef, nextProfile);

      return { status: 'created', share: this.stripDigest(stored) };
    });
  }

  async listOwnerShares(
    ownerId: string
  ): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }> {
    const [deletionSnap, sharesSnap] = await Promise.all([
      this.deletionsCol().doc(ownerId).get(),
      this.sharesCol().where('ownerId', '==', ownerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const list = sharesSnap.docs
      .map((doc) => doc.data())
      .filter((s) => s.revokedAt === null)
      .sort((a, b) => b.expiresAt.localeCompare(a.expiresAt))
      .map((s) => this.stripDigest(s));

    return { status: 'ok', shares: list };
  }

  async listPartnerShares(
    partnerId: string
  ): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }> {
    const [deletionSnap, sharesSnap] = await Promise.all([
      this.deletionsCol().doc(partnerId).get(),
      this.sharesCol().where('partnerId', '==', partnerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const activeShares = sharesSnap.docs
      .map((doc) => doc.data())
      .filter((s) => s.revokedAt === null)
      .sort((a, b) => b.expiresAt.localeCompare(a.expiresAt));

    const uniqueOwnerIds = Array.from(new Set(activeShares.map((s) => s.ownerId)));
    const ownerDeletions = await Promise.all(
      uniqueOwnerIds.map(async (id) => ({
        id,
        deleted: (await this.deletionsCol().doc(id).get()).exists
      }))
    );
    const deletedOwners = new Set(ownerDeletions.filter((o) => o.deleted).map((o) => o.id));

    return {
      status: 'ok',
      shares: activeShares
        .filter((s) => !deletedOwners.has(s.ownerId))
        .map((s) => this.stripDigest(s))
    };
  }

  async redeemShare(input: {
    partnerId: string;
    inviteDigest: Buffer;
    now: Date;
  }): Promise<ShareRedeemResult> {
    const digestHex = input.inviteDigest.toString('hex');
    const [partnerDeletionSnap, matchingSnap] = await Promise.all([
      this.deletionsCol().doc(input.partnerId).get(),
      this.sharesCol().where('inviteDigestHex', '==', digestHex).limit(1).get()
    ]);

    if (partnerDeletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const matchedDoc = matchingSnap.docs[0];
    if (!matchedDoc) {
      return { status: 'unavailable' };
    }

    const shareRef = matchedDoc.ref;
    const ownerIdHint = matchedDoc.data().ownerId;

    return this.db.runTransaction(async (tx) => {
      const [partnerDelSnap, shareSnap, ownerDelSnap, ownerSharesSnap, ownerProfileSnap] =
        await Promise.all([
          tx.get(this.deletionsCol().doc(input.partnerId)),
          tx.get(shareRef),
          tx.get(this.deletionsCol().doc(ownerIdHint)),
          tx.get(this.sharesCol().where('ownerId', '==', ownerIdHint)),
          tx.get(this.profilesCol().doc(ownerIdHint))
        ]);

      if (partnerDelSnap.exists) {
        return { status: 'deletion_pending' };
      }

      const target = shareSnap.data();
      if (
        !target ||
        target.partnerId !== null ||
        target.revokedAt !== null ||
        new Date(target.expiresAt).getTime() <= input.now.getTime() ||
        target.ownerId === input.partnerId ||
        ownerDelSnap.exists
      ) {
        return { status: 'unavailable' };
      }

      const duplicateActive = ownerSharesSnap.docs
        .map((doc) => doc.data())
        .some((s) => s.partnerId === input.partnerId && s.revokedAt === null);

      if (duplicateActive) {
        return { status: 'already_connected' };
      }

      const updated: StoredShare = {
        ...target,
        partnerId: input.partnerId
      };
      const nextProfile = this.nextProfileForSyncBump(target.ownerId, ownerProfileSnap.data());
      tx.set(shareRef, updated);
      tx.set(this.profilesCol().doc(target.ownerId), nextProfile);

      return { status: 'redeemed', share: this.stripDigest(updated) };
    });
  }

  async updateShare(input: {
    shareId: string;
    ownerId: string;
    showWindow: boolean;
    showCare: boolean;
    supportRequest: string | null;
  }): Promise<ShareUpdateResult> {
    const deletionRef = this.deletionsCol().doc(input.ownerId);
    const shareRef = this.sharesCol().doc(input.shareId);
    const profileRef = this.profilesCol().doc(input.ownerId);

    return this.db.runTransaction(async (tx) => {
      const [deletionSnap, shareSnap, profileSnap] = await Promise.all([
        tx.get(deletionRef),
        tx.get(shareRef),
        tx.get(profileRef)
      ]);

      if (deletionSnap.exists) {
        return { status: 'deletion_pending' };
      }

      const share = shareSnap.data();
      if (!share || share.ownerId !== input.ownerId || share.revokedAt !== null) {
        return { status: 'not_found' };
      }

      const updated: StoredShare = {
        ...share,
        showWindow: input.showWindow,
        showCare: input.showCare,
        supportRequest: input.supportRequest
      };
      const nextProfile = this.nextProfileForSyncBump(input.ownerId, profileSnap.data());
      tx.set(shareRef, updated);
      tx.set(profileRef, nextProfile);

      return { status: 'updated', share: this.stripDigest(updated) };
    });
  }

  async revokeShare(input: {
    shareId: string;
    actingUserId: string;
    now: Date;
  }): Promise<ShareRevokeResult> {
    const shareRef = this.sharesCol().doc(input.shareId);

    return this.db.runTransaction(async (tx) => {
      const shareSnap = await tx.get(shareRef);
      const share = shareSnap.data();
      if (
        !share ||
        share.revokedAt !== null ||
        (share.ownerId !== input.actingUserId && share.partnerId !== input.actingUserId)
      ) {
        return { status: 'not_found' };
      }

      const profileRef = this.profilesCol().doc(share.ownerId);
      const profileSnap = await tx.get(profileRef);
      const revokedAt = input.now.toISOString();

      tx.set(shareRef, {
        ...share,
        revokedAt
      });
      tx.set(profileRef, this.nextProfileForSyncBump(share.ownerId, profileSnap.data()));

      return { status: 'revoked', id: share.id, revokedAt };
    });
  }

  async getSharedView(input: {
    shareId: string;
    partnerId: string;
  }): Promise<SharedReadResult> {
    const [partnerDeletionSnap, shareSnap] = await Promise.all([
      this.deletionsCol().doc(input.partnerId).get(),
      this.sharesCol().doc(input.shareId).get()
    ]);

    if (partnerDeletionSnap.exists) {
      return { status: 'not_found' };
    }

    const share = shareSnap.data();
    if (!share || share.partnerId !== input.partnerId || share.revokedAt !== null) {
      return { status: 'not_found' };
    }

    const ownerDeletionSnap = await this.deletionsCol().doc(share.ownerId).get();
    if (ownerDeletionSnap.exists) {
      return { status: 'not_found' };
    }

    let forecast = null;
    let periods: Array<{ startsOn: LocalDate; endsOn: LocalDate | null }> = [];
    let usualCycleLength: number | null = null;
    let medianCycleLength: number | null = null;
    let irregularMode = false;

    if (share.showWindow) {
      const [periodsSnap, profileSnap] = await Promise.all([
        this.periodsCol().where('ownerId', '==', share.ownerId).get(),
        this.profilesCol().doc(share.ownerId).get()
      ]);

      const activePeriods = periodsSnap.docs
        .map((doc) => doc.data())
        .filter((p) => !p.deleted)
        .sort((a, b) => compareLocalDates(b.startsOn, a.startsOn));

      periods = activePeriods.slice(0, 24).map((p) => ({
        startsOn: p.startsOn,
        endsOn: p.endsOn
      }));

      const starts = activePeriods.slice(0, FORECAST_MAX_STARTS).map((p) => p.startsOn);
      const profile = profileSnap.data();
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
    const [partnerDeletionSnap, shareSnap] = await Promise.all([
      this.deletionsCol().doc(input.partnerId).get(),
      this.sharesCol().doc(input.shareId).get()
    ]);

    if (partnerDeletionSnap.exists) {
      return { status: 'not_found' };
    }

    const share = shareSnap.data();
    if (!share || share.partnerId !== input.partnerId || share.revokedAt !== null) {
      return { status: 'not_found' };
    }

    const ownerDeletionSnap = await this.deletionsCol().doc(share.ownerId).get();
    if (ownerDeletionSnap.exists) {
      return { status: 'not_found' };
    }

    if (!share.showCare) {
      return {
        status: 'ok',
        care: { active: false, products: [] }
      };
    }

    const [periodsSnap, profileSnap, careSnap] = await Promise.all([
      this.periodsCol().where('ownerId', '==', share.ownerId).get(),
      this.profilesCol().doc(share.ownerId).get(),
      this.carePreferencesCol().doc(share.ownerId).get()
    ]);

    const latestPeriod =
      periodsSnap.docs
        .map((doc) => doc.data())
        .filter((p) => !p.deleted)
        .sort((a, b) => compareLocalDates(b.startsOn, a.startsOn))[0] ?? null;

    const timeZone = profileSnap.data()?.timeZone ?? 'UTC';
    if (!isCarePeriodActive(latestPeriod, input.now, timeZone)) {
      return {
        status: 'ok',
        care: { active: false, products: [] }
      };
    }

    const hiddenCategories = careSnap.data()?.hiddenCategories ?? [];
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
    const [deletionSnap, profileSnap, periodsSnap, logsSnap] = await Promise.all([
      this.deletionsCol().doc(ownerId).get(),
      this.profilesCol().doc(ownerId).get(),
      this.periodsCol().where('ownerId', '==', ownerId).get(),
      this.dailyLogsCol().where('ownerId', '==', ownerId).get()
    ]);

    if (deletionSnap.exists) {
      return { status: 'deletion_pending' };
    }

    const periods = periodsSnap.docs
      .map((doc) => ({ ...doc.data() }))
      .sort((a, b) => {
        const cmp = compareLocalDates(b.startsOn, a.startsOn);
        return cmp !== 0 ? cmp : a.id.localeCompare(b.id);
      });

    const dailyLogs = logsSnap.docs
      .map((doc) => doc.data())
      .sort((a, b) => compareLocalDates(b.logDate, a.logDate))
      .map((d) => this.toDailyLogRecord(d));

    const usualCycleLength = profileSnap.data()?.usualCycleLength ?? null;
    const value = await exporter({ periods, dailyLogs, usualCycleLength });
    return { status: 'ok', value };
  }

  async markAccountDeletionPending(ownerId: string, now: Date): Promise<DeletionRecord> {
    const deletionRef = this.deletionsCol().doc(ownerId);

    return this.db.runTransaction(async (tx) => {
      const snap = await tx.get(deletionRef);
      const existing = snap.data();
      if (existing) {
        return { ...existing };
      }
      const record: DeletionRecord = {
        ownerId,
        requestedAt: now.toISOString()
      };
      tx.set(deletionRef, record);
      return { ...record };
    });
  }

  async listPendingDeletions(limit = 100): Promise<DeletionRecord[]> {
    const snap = await this.deletionsCol().get();
    return snap.docs
      .map((doc) => ({ ...doc.data() }))
      .sort((a, b) => a.requestedAt.localeCompare(b.requestedAt))
      .slice(0, limit);
  }

  async completeAccountDeletionCleanup(ownerId: string): Promise<void> {
    const [periodsSnap, logsSnap, ownerSharesSnap, partnerSharesSnap] = await Promise.all([
      this.periodsCol().where('ownerId', '==', ownerId).get(),
      this.dailyLogsCol().where('ownerId', '==', ownerId).get(),
      this.sharesCol().where('ownerId', '==', ownerId).get(),
      this.sharesCol().where('partnerId', '==', ownerId).get()
    ]);

    const refs = new Map<string, DocumentReference>();
    for (const doc of periodsSnap.docs) {
      refs.set(doc.ref.path, doc.ref);
    }
    for (const doc of logsSnap.docs) {
      refs.set(doc.ref.path, doc.ref);
    }
    for (const doc of ownerSharesSnap.docs) {
      refs.set(doc.ref.path, doc.ref);
    }
    for (const doc of partnerSharesSnap.docs) {
      refs.set(doc.ref.path, doc.ref);
    }

    const profileRef = this.profilesCol().doc(ownerId);
    const careRef = this.carePreferencesCol().doc(ownerId);
    const deletionRef = this.deletionsCol().doc(ownerId);
    refs.set(profileRef.path, profileRef);
    refs.set(careRef.path, careRef);
    refs.set(deletionRef.path, deletionRef);

    const allRefs = Array.from(refs.values());
    const chunkSize = 400;
    for (let i = 0; i < allRefs.length; i += chunkSize) {
      const batch = this.db.batch();
      for (const ref of allRefs.slice(i, i + chunkSize)) {
        batch.delete(ref);
      }
      await batch.commit();
    }
  }
}
