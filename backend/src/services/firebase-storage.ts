import { randomUUID } from 'node:crypto';
import type { Storage } from 'firebase-admin/storage';
import type { StorageClient, StoredFeedbackUpload } from './storage.js';

const SAFE_UID_REGEX = /^[A-Za-z0-9:_-]{1,128}$/;
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function assertValidUid(uid: string): void {
  if (!SAFE_UID_REGEX.test(uid)) {
    throw new Error('Owner ID must be a valid user identifier');
  }
}

/**
 * StorageClient implementation backed by Firebase Storage (GCS) under a shared prefix.
 */
export class FirebaseStorageClient implements StorageClient {
  public readonly bucket: string;
  public readonly feedbackBucket: string;
  private readonly storage: Storage;
  private readonly prefix: string;

  constructor(options: {
    storage: Storage;
    bucket?: string | undefined;
    prefix?: string | undefined;
  }) {
    this.storage = options.storage;
    const resolvedBucket = options.bucket ?? options.storage.bucket().name;
    this.bucket = resolvedBucket;
    this.feedbackBucket = resolvedBucket;
    this.prefix = (options.prefix ?? 'lunara').replace(/^\/+|\/+$/g, '');
  }

  private getBucket() {
    return this.storage.bucket(this.bucket);
  }

  async uploadOwnerExport(ownerId: string, payloadJson: string): Promise<string> {
    assertValidUid(ownerId);
    const objectPath = `${this.prefix}/exports/${ownerId}/${randomUUID()}.json`;
    const file = this.getBucket().file(objectPath);
    await file.save(payloadJson, {
      contentType: 'application/json',
      resumable: false,
      metadata: {
        cacheControl: 'no-store'
      }
    });
    return objectPath;
  }

  async uploadFeedback(
    userId: string,
    feedbackId: string,
    reportJson: string,
    screenshot?: { bytes: Uint8Array; mimeType: 'image/jpeg' | 'image/png' }
  ): Promise<StoredFeedbackUpload> {
    assertValidUid(userId);
    if (!UUID_REGEX.test(feedbackId)) {
      throw new Error('Feedback feedbackId must be a valid UUID');
    }

    const bucket = this.getBucket();
    const reportPath = `${this.prefix}/feedback/${userId}/${feedbackId}/report.json`;
    await bucket.file(reportPath).save(reportJson, {
      contentType: 'application/json',
      resumable: false,
      metadata: {
        cacheControl: 'no-store'
      }
    });

    let screenshotPath: string | null = null;
    if (screenshot && screenshot.bytes.byteLength > 0) {
      const ext = screenshot.mimeType === 'image/png' ? 'png' : 'jpg';
      screenshotPath = `${this.prefix}/feedback/${userId}/${feedbackId}/screenshot.${ext}`;
      await bucket.file(screenshotPath).save(Buffer.from(screenshot.bytes), {
        contentType: screenshot.mimeType,
        resumable: false,
        metadata: {
          cacheControl: 'no-store'
        }
      });
    }

    return { reportPath, screenshotPath };
  }

  async deleteOwnerExports(ownerId: string): Promise<number> {
    assertValidUid(ownerId);
    const [files] = await this.getBucket().getFiles({
      prefix: `${this.prefix}/exports/${ownerId}/`
    });
    await Promise.all(files.map((file) => file.delete({ ignoreNotFound: true })));
    return files.length;
  }

  async deleteExpiredExports(cutoff: Date): Promise<number> {
    const [files] = await this.getBucket().getFiles({
      prefix: `${this.prefix}/exports/`
    });
    const expired = files.filter((file) => {
      const created = file.metadata.timeCreated ?? file.metadata.updated;
      if (!created) {
        return false;
      }
      return new Date(created).getTime() <= cutoff.getTime();
    });
    await Promise.all(expired.map((file) => file.delete({ ignoreNotFound: true })));
    return expired.length;
  }
}
