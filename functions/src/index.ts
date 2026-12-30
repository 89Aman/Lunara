import { getApp, getApps, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore, type DocumentReference } from 'firebase-admin/firestore';
import { getStorage } from 'firebase-admin/storage';
import { logger } from 'firebase-functions';
import { onDocumentCreated } from 'firebase-functions/v2/firestore';

const STORAGE_BUCKET = 'personal-use-d8775.firebasestorage.app';
const COLLECTION_PREFIX = 'lunara_';
const STORAGE_PREFIX = 'lunara';
const SAFE_UID_REGEX = /^[A-Za-z0-9:_-]{1,128}$/;

function getFirebase() {
  const app =
    getApps().length > 0
      ? getApp()
      : initializeApp({ storageBucket: STORAGE_BUCKET });
  return {
    auth: getAuth(app),
    db: getFirestore(app),
    storage: getStorage(app)
  };
}

/**
 * Event-driven account purge triggered when a user creates lunara_deletions/{ownerId}.
 * Order: delete Storage exports -> delete Firebase Auth user -> purge lunara_* Firestore docs.
 * Every step is idempotent so Eventarc/Functions retries are safe.
 */
export const purgeDeletedLunaraAccount = onDocumentCreated(
  {
    document: `${COLLECTION_PREFIX}deletions/{ownerId}`,
    region: 'asia-south1',
    retry: true,
    maxInstances: 3,
    memory: '256MiB',
    timeoutSeconds: 120
  },
  async (event) => {
    const ownerId = event.params.ownerId;
    if (!SAFE_UID_REGEX.test(ownerId)) {
      logger.warn('Skipping account purge for invalid ownerId format');
      return;
    }

    const { auth, db, storage } = getFirebase();

    // 1. Delete user exports from Storage under lunara/exports/{ownerId}/.
    const bucket = storage.bucket(STORAGE_BUCKET);
    const [files] = await bucket.getFiles({
      prefix: `${STORAGE_PREFIX}/exports/${ownerId}/`
    });
    await Promise.all(files.map((file) => file.delete({ ignoreNotFound: true })));

    // 2. Delete Firebase Auth user (ignore if already deleted).
    try {
      await auth.deleteUser(ownerId);
    } catch (error) {
      const code = (error as { code?: string } | null)?.code;
      if (code !== 'auth/user-not-found') {
        throw error;
      }
    }

    // 3. Purge all owner/partner documents across lunara_* collections.
    const periodsCol = db.collection(`${COLLECTION_PREFIX}periods`);
    const logsCol = db.collection(`${COLLECTION_PREFIX}daily_logs`);
    const sharesCol = db.collection(`${COLLECTION_PREFIX}shares`);

    const [periodsSnap, logsSnap, ownerSharesSnap, partnerSharesSnap] = await Promise.all([
      periodsCol.where('ownerId', '==', ownerId).get(),
      logsCol.where('ownerId', '==', ownerId).get(),
      sharesCol.where('ownerId', '==', ownerId).get(),
      sharesCol.where('partnerId', '==', ownerId).get()
    ]);

    const refs = new Map<string, DocumentReference>();
    for (const doc of periodsSnap.docs) refs.set(doc.ref.path, doc.ref);
    for (const doc of logsSnap.docs) refs.set(doc.ref.path, doc.ref);
    for (const doc of ownerSharesSnap.docs) refs.set(doc.ref.path, doc.ref);
    for (const doc of partnerSharesSnap.docs) refs.set(doc.ref.path, doc.ref);

    for (const ref of [
      db.collection(`${COLLECTION_PREFIX}profiles`).doc(ownerId),
      db.collection(`${COLLECTION_PREFIX}care_preferences`).doc(ownerId),
      db.collection(`${COLLECTION_PREFIX}deletions`).doc(ownerId)
    ]) {
      refs.set(ref.path, ref);
    }

    const allRefs = Array.from(refs.values());
    const chunkSize = 400;
    for (let i = 0; i < allRefs.length; i += chunkSize) {
      const batch = db.batch();
      for (const ref of allRefs.slice(i, i + chunkSize)) {
        batch.delete(ref);
      }
      await batch.commit();
    }

    logger.info('Completed Lunara account purge', {
      exportsDeleted: files.length,
      firestoreDocsDeleted: allRefs.length
    });
  }
);
