import type { TrackerRepository } from '../db/repository.js';
import type { AuthAdminClient } from './auth-admin.js';
import type { StorageClient } from './storage.js';

export interface CleanupJobSummary {
  pendingDeletionsFound: number;
  deletionsCompleted: number;
  deletionsFailed: number;
  expiredExportsRemoved: number;
}

export interface PurgeAccountResult {
  completed: boolean;
}

export async function purgeSingleAccount(
  ownerId: string,
  deps: {
    repository: TrackerRepository;
    storage: StorageClient;
    authAdmin: AuthAdminClient;
  }
): Promise<PurgeAccountResult> {
  // Always delete Storage objects BEFORE deleting the Auth user.
  await deps.storage.deleteOwnerExports(ownerId);
  await deps.authAdmin.deleteUser(ownerId);
  await deps.repository.completeAccountDeletionCleanup(ownerId);
  return { completed: true };
}

export async function runCleanupJob(deps: {
  repository: TrackerRepository;
  storage: StorageClient;
  authAdmin: AuthAdminClient;
  exportTtlHours: number;
  now?: Date;
  onError?: (context: { step: 'account_purge' | 'expired_exports'; error: unknown }) => void;
}): Promise<CleanupJobSummary> {
  const now = deps.now ?? new Date();
  const pending = await deps.repository.listPendingDeletions(500);

  let deletionsCompleted = 0;
  let deletionsFailed = 0;

  for (const entry of pending) {
    try {
      await purgeSingleAccount(entry.ownerId, {
        repository: deps.repository,
        storage: deps.storage,
        authAdmin: deps.authAdmin
      });
      deletionsCompleted += 1;
    } catch (error) {
      deletionsFailed += 1;
      deps.onError?.({ step: 'account_purge', error });
    }
  }

  let expiredExportsRemoved = 0;
  try {
    const cutoff = new Date(now.getTime() - deps.exportTtlHours * 3_600_000);
    expiredExportsRemoved = await deps.storage.deleteExpiredExports(cutoff);
  } catch (error) {
    deps.onError?.({ step: 'expired_exports', error });
    throw error;
  }

  return {
    pendingDeletionsFound: pending.length,
    deletionsCompleted,
    deletionsFailed,
    expiredExportsRemoved
  };
}
