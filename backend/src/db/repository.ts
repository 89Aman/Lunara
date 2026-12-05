import type { LocalDate } from '../domain/date.js';
import type {
  DeletionRecord,
  PeriodRecord,
  PeriodUpsertInput,
  PeriodUpsertResult,
  SharedViewResult,
  ShareRecord
} from '../domain/types.js';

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

export interface OwnerExportSnapshot {
  periods: PeriodRecord[];
}

export type OwnerExportResult =
  | { status: 'ok'; snapshot: OwnerExportSnapshot }
  | { status: 'deletion_pending' };

export interface TrackerRepository {
  isDeletionPending(ownerId: string): Promise<boolean>;

  listOwnerPeriods(ownerId: string): Promise<{ status: 'ok'; periods: PeriodRecord[] } | { status: 'deletion_pending' }>;
  listOwnerActiveStarts(ownerId: string, limit: number): Promise<{ status: 'ok'; starts: LocalDate[] } | { status: 'deletion_pending' }>;
  upsertPeriod(input: PeriodUpsertInput): Promise<PeriodUpsertResult>;

  createShare(input: {
    ownerId: string;
    inviteDigest: Buffer;
    expiresAt: Date;
    showWindow: boolean;
    supportRequest: string | null;
  }): Promise<ShareCreateResult>;

  listOwnerShares(ownerId: string): Promise<{ status: 'ok'; shares: ShareRecord[] } | { status: 'deletion_pending' }>;

  redeemShare(input: {
    partnerId: string;
    inviteDigest: Buffer;
    now: Date;
  }): Promise<ShareRedeemResult>;

  updateShare(input: {
    shareId: string;
    ownerId: string;
    showWindow: boolean;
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
