import type { LocalDate } from '../domain/date.js';
import type {
  CarePreferences,
  DailyLogRecord,
  DailyLogUpsertInput,
  DailyLogUpsertResult,
  DeletionRecord,
  OnboardingState,
  OwnerBootstrapData,
  OwnerBootstrapOptions,
  PeriodRecord,
  PeriodUpsertInput,
  PeriodUpsertResult,
  ProfileSettingsUpdateInput,
  ProfileSettingsUpdateResult,
  SharedCareResult,
  SharedViewResult,
  ShareRecord
} from '../domain/types.js';

export type OnboardingCompleteResult =
  | { status: 'completed'; onboarding: OnboardingState }
  | { status: 'already_completed' }
  | { status: 'overlap' }
  | { status: 'deletion_pending' };

export type ShareCreateResult =
  | { status: 'created'; share: ShareRecord }
  | { status: 'deletion_pending' };

export type ShareRedeemResult =
  | { status: 'redeemed'; share: ShareRecord }
  | { status: 'already_connected' }
  | { status: 'unavailable' }
  | { status: 'deletion_pending' };

export type ShareUpdateResult =
  | { status: 'updated'; share: ShareRecord }
  | { status: 'not_found' }
  | { status: 'deletion_pending' };

export type ShareRevokeResult =
  | { status: 'revoked'; id: string; revokedAt: string }
  | { status: 'not_found' };

export type SharedReadResult =
  | { status: 'ok'; view: SharedViewResult }
  | { status: 'not_found' };

export type SharedCareReadResult =
  | { status: 'ok'; care: SharedCareResult }
  | { status: 'not_found' };

export interface OwnerExportSnapshot {
  periods: PeriodRecord[];
  dailyLogs: DailyLogRecord[];
  usualCycleLength: number | null;
}

export type OwnerExportResult =
  | { status: 'ok'; snapshot: OwnerExportSnapshot }
  | { status: 'deletion_pending' };

export type OwnerBootstrapResult =
  | { status: 'ok'; data: OwnerBootstrapData }
  | { status: 'deletion_pending' };

export type OwnerSyncVersionResult =
  | { status: 'ok'; syncVersion: number }
  | { status: 'deletion_pending' };

export interface TrackerRepository {
  isDeletionPending(ownerId: string): Promise<boolean>;

  getOwnerSyncVersion(ownerId: string): Promise<OwnerSyncVersionResult>;

  getOwnerBootstrap(ownerId: string, options?: OwnerBootstrapOptions): Promise<OwnerBootstrapResult>;

  updateProfileSettings(input: ProfileSettingsUpdateInput): Promise<ProfileSettingsUpdateResult>;

  listOwnerDailyLogs(
    ownerId: string,
    range: { from: LocalDate; to: LocalDate }
  ): Promise<{ status: 'ok'; dailyLogs: DailyLogRecord[] } | { status: 'deletion_pending' }>;

  upsertDailyLog(input: DailyLogUpsertInput): Promise<DailyLogUpsertResult>;

  getOnboarding(
    ownerId: string
  ): Promise<{ status: 'ok'; onboarding: OnboardingState } | { status: 'deletion_pending' }>;

  completeOnboarding(input: {
    ownerId: string;
    usualCycleLength: number | null;
    startDate: LocalDate | null;
    timeZone?: string | undefined;
    now: Date;
  }): Promise<OnboardingCompleteResult>;

  listOwnerPeriods(ownerId: string): Promise<{ status: 'ok'; periods: PeriodRecord[] } | { status: 'deletion_pending' }>;
  listOwnerActiveStarts(ownerId: string, limit: number): Promise<{ status: 'ok'; starts: LocalDate[] } | { status: 'deletion_pending' }>;
  getOwnerForecastInputs(
    ownerId: string,
    limit: number
  ): Promise<
    { status: 'ok'; starts: LocalDate[]; usualCycleLength: number | null } | { status: 'deletion_pending' }
  >;
  upsertPeriod(input: PeriodUpsertInput): Promise<PeriodUpsertResult>;

  getCarePreferences(
    ownerId: string
  ): Promise<{ status: 'ok'; preferences: CarePreferences } | { status: 'deletion_pending' }>;

  updateCarePreferences(input: {
    ownerId: string;
    hiddenCategories: string[];
    now: Date;
  }): Promise<{ status: 'ok'; preferences: CarePreferences } | { status: 'deletion_pending' }>;

  createShare(input: {
    ownerId: string;
    inviteDigest: Buffer;
    expiresAt: Date;
    showWindow: boolean;
    showCare: boolean;
    supportRequest: string | null;
  }): Promise<ShareCreateResult>;

  listOwnerShares(ownerId: string): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }>;
  listPartnerShares(partnerId: string): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }>;

  redeemShare(input: {
    partnerId: string;
    inviteDigest: Buffer;
    now: Date;
  }): Promise<ShareRedeemResult>;

  updateShare(input: {
    shareId: string;
    ownerId: string;
    showWindow: boolean;
    showCare: boolean;
    supportRequest: string | null;
  }): Promise<ShareUpdateResult>;

  revokeShare(input: {
    shareId: string;
    actingUserId: string;
    now: Date;
  }): Promise<ShareRevokeResult>;

  getSharedView(input: {
    shareId: string;
    partnerId: string;
  }): Promise<SharedReadResult>;

  getSharedCare(input: {
    shareId: string;
    partnerId: string;
    now: Date;
  }): Promise<SharedCareReadResult>;

  /**
   * Executes an export callback while holding a per-owner lifecycle lock
   * so export generation is serialized with account deletion.
   */
  runOwnerExport<T>(
    ownerId: string,
    exporter: (snapshot: OwnerExportSnapshot) => Promise<T>
  ): Promise<{ status: 'ok'; value: T } | { status: 'deletion_pending' }>;

  markAccountDeletionPending(ownerId: string, now: Date): Promise<DeletionRecord>;
  listPendingDeletions(limit?: number): Promise<DeletionRecord[]>;
  completeAccountDeletionCleanup(ownerId: string): Promise<void>;
}
