import { randomUUID } from 'node:crypto';

const SAFE_OWNER_PREFIX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const SAFE_OBJECT_PATH =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.json$/i;

export interface StoredExportObject {
  path: string;
  createdAt: Date;
  content: string;
}

export interface StoredFeedbackUpload {
  reportPath: string;
  screenshotPath: string | null;
}

export interface StorageClient {
  readonly bucket: string;
  readonly feedbackBucket: string;
  uploadOwnerExport(ownerId: string, payloadJson: string, now?: Date): Promise<string>;
  uploadFeedback(
    userId: string,
    feedbackId: string,
    reportJson: string,
    screenshot?: { bytes: Uint8Array; mimeType: 'image/jpeg' | 'image/png' },
    now?: Date
  ): Promise<StoredFeedbackUpload>;
  deleteOwnerExports(ownerId: string): Promise<number>;
  deleteExpiredExports(cutoff: Date): Promise<number>;
}

export function buildOwnerExportPath(ownerId: string): string {
  if (!SAFE_OWNER_PREFIX.test(ownerId)) {
    throw new Error('Owner ID must be a valid UUID');
  }
  const objectPath = `${ownerId}/${randomUUID()}.json`;
  if (!SAFE_OBJECT_PATH.test(objectPath)) {
    throw new Error('Generated export path failed validation');
  }
  return objectPath;
}

interface SupabaseListItem {
  name: string;
  id: string | null;
  created_at?: string | null;
  updated_at?: string | null;
}

export class SupabaseStorageClient implements StorageClient {
  public readonly bucket: string;
  public readonly feedbackBucket: string;
  private readonly baseUrl: string;
  private readonly serviceRoleKey: string;

  constructor(options: {
    supabaseUrl: string;
    serviceRoleKey: string;
    bucket: string;
    feedbackBucket?: string;
  }) {
    this.baseUrl = options.supabaseUrl.replace(/\/+$/, '');
    this.serviceRoleKey = options.serviceRoleKey;
    this.bucket = options.bucket;
    this.feedbackBucket = options.feedbackBucket ?? 'feedback';
  }

  private headers(contentType?: string): Record<string, string> {
    const base: Record<string, string> = {
      Authorization: `Bearer ${this.serviceRoleKey}`,
      apikey: this.serviceRoleKey
    };
    if (contentType) {
      base['Content-Type'] = contentType;
    }
    return base;
  }

  async uploadOwnerExport(ownerId: string, payloadJson: string): Promise<string> {
    const objectPath = buildOwnerExportPath(ownerId);
    const url = `${this.baseUrl}/storage/v1/object/${encodeURIComponent(this.bucket)}/${objectPath}`;
    const response = await fetch(url, {
      method: 'POST',
      headers: {
        ...this.headers('application/json'),
        'x-upsert': 'false',
        'cache-control': 'no-store'
      },
      body: payloadJson
    });

    if (!response.ok) {
      throw new Error(`Storage upload failed with status ${response.status}`);
    }
    return objectPath;
  }

  async uploadFeedback(
    userId: string,
    feedbackId: string,
    reportJson: string,
    screenshot?: { bytes: Uint8Array; mimeType: 'image/jpeg' | 'image/png' }
  ): Promise<StoredFeedbackUpload> {
    if (!SAFE_OWNER_PREFIX.test(userId) || !SAFE_OWNER_PREFIX.test(feedbackId)) {
      throw new Error('Feedback userId and feedbackId must be valid UUIDs');
    }

    const reportPath = `${userId}/${feedbackId}/report.json`;
    const reportUrl = `${this.baseUrl}/storage/v1/object/${encodeURIComponent(this.feedbackBucket)}/${reportPath}`;
    const reportRes = await fetch(reportUrl, {
      method: 'POST',
      headers: {
        ...this.headers('application/json'),
        'x-upsert': 'false',
        'cache-control': 'no-store'
      },
      body: reportJson
    });
    if (!reportRes.ok) {
      throw new Error(`Feedback report upload failed with status ${reportRes.status}`);
    }

    let screenshotPath: string | null = null;
    if (screenshot && screenshot.bytes.byteLength > 0) {
      const ext = screenshot.mimeType === 'image/png' ? 'png' : 'jpg';
      screenshotPath = `${userId}/${feedbackId}/screenshot.${ext}`;
      const shotUrl = `${this.baseUrl}/storage/v1/object/${encodeURIComponent(this.feedbackBucket)}/${screenshotPath}`;
      const shotRes = await fetch(shotUrl, {
        method: 'POST',
        headers: {
          ...this.headers(screenshot.mimeType),
          'x-upsert': 'false',
          'cache-control': 'no-store'
        },
        body: Buffer.from(screenshot.bytes)
      });
      if (!shotRes.ok) {
        throw new Error(`Feedback screenshot upload failed with status ${shotRes.status}`);
      }
    }

    return { reportPath, screenshotPath };
  }

  private async listPrefix(prefix: string): Promise<SupabaseListItem[]> {
    const results: SupabaseListItem[] = [];
    let offset = 0;
    const limit = 100;

    while (true) {
      const url = `${this.baseUrl}/storage/v1/object/list/${encodeURIComponent(this.bucket)}`;
      const response = await fetch(url, {
        method: 'POST',
        headers: this.headers('application/json'),
        body: JSON.stringify({
          prefix,
          limit,
          offset,
          sortBy: { column: 'name', order: 'asc' }
        })
      });

      if (!response.ok) {
        throw new Error(`Storage list failed with status ${response.status}`);
      }

      const page = (await response.json()) as SupabaseListItem[];
      results.push(...page);
      if (page.length < limit) {
        break;
      }
      offset += limit;
    }

    return results;
  }

  private async removePaths(paths: string[]): Promise<number> {
    if (paths.length === 0) {
      return 0;
    }

    const url = `${this.baseUrl}/storage/v1/object/${encodeURIComponent(this.bucket)}`;
    const response = await fetch(url, {
      method: 'DELETE',
      headers: this.headers('application/json'),
      body: JSON.stringify({ prefixes: paths })
    });

    if (!response.ok) {
      throw new Error(`Storage delete failed with status ${response.status}`);
    }
    return paths.length;
  }

  async deleteOwnerExports(ownerId: string): Promise<number> {
    if (!SAFE_OWNER_PREFIX.test(ownerId)) {
      throw new Error('Owner ID must be a valid UUID');
    }
    const items = await this.listPrefix(ownerId);
    const paths = items
      .filter((item) => item.id !== null)
      .map((item) => `${ownerId}/${item.name}`)
      .filter((path) => SAFE_OBJECT_PATH.test(path));

    return this.removePaths(paths);
  }

  async deleteExpiredExports(cutoff: Date): Promise<number> {
    const folders = await this.listPrefix('');
    const expiredPaths: string[] = [];

    for (const folder of folders) {
      if (!SAFE_OWNER_PREFIX.test(folder.name)) {
        continue;
      }
      const files = await this.listPrefix(folder.name);
      for (const file of files) {
        if (file.id === null) {
          continue;
        }
        const timestamp = file.created_at ?? file.updated_at;
        if (!timestamp) {
          continue;
        }
        if (new Date(timestamp).getTime() <= cutoff.getTime()) {
          const fullPath = `${folder.name}/${file.name}`;
          if (SAFE_OBJECT_PATH.test(fullPath)) {
            expiredPaths.push(fullPath);
          }
        }
      }
    }

    return this.removePaths(expiredPaths);
  }
}

export class InMemoryStorageClient implements StorageClient {
  public readonly bucket: string;
  public readonly feedbackBucket: string;
  public readonly objects = new Map<string, StoredExportObject>();
  public readonly feedbackObjects = new Map<string, { content: string | Uint8Array; mimeType: string; createdAt: Date }>();
  public failNextDeleteForOwner: Set<string> = new Set();

  constructor(bucket = 'tracker-exports', feedbackBucket = 'feedback') {
    this.bucket = bucket;
    this.feedbackBucket = feedbackBucket;
  }

  async uploadOwnerExport(ownerId: string, payloadJson: string, now: Date = new Date()): Promise<string> {
    const objectPath = buildOwnerExportPath(ownerId);
    this.objects.set(objectPath, {
      path: objectPath,
      createdAt: now,
      content: payloadJson
    });
    return objectPath;
  }

  async uploadFeedback(
    userId: string,
    feedbackId: string,
    reportJson: string,
    screenshot?: { bytes: Uint8Array; mimeType: 'image/jpeg' | 'image/png' },
    now: Date = new Date()
  ): Promise<StoredFeedbackUpload> {
    if (!SAFE_OWNER_PREFIX.test(userId) || !SAFE_OWNER_PREFIX.test(feedbackId)) {
      throw new Error('Feedback userId and feedbackId must be valid UUIDs');
    }
    const reportPath = `${userId}/${feedbackId}/report.json`;
    this.feedbackObjects.set(reportPath, {
      content: reportJson,
      mimeType: 'application/json',
      createdAt: now
    });
    let screenshotPath: string | null = null;
    if (screenshot && screenshot.bytes.byteLength > 0) {
      const ext = screenshot.mimeType === 'image/png' ? 'png' : 'jpg';
      screenshotPath = `${userId}/${feedbackId}/screenshot.${ext}`;
      this.feedbackObjects.set(screenshotPath, {
        content: screenshot.bytes,
        mimeType: screenshot.mimeType,
        createdAt: now
      });
    }
    return { reportPath, screenshotPath };
  }

  async deleteOwnerExports(ownerId: string): Promise<number> {
    if (this.failNextDeleteForOwner.has(ownerId)) {
      this.failNextDeleteForOwner.delete(ownerId);
      throw new Error('Simulated storage deletion failure');
    }
    const prefix = `${ownerId}/`;
    let deleted = 0;
    for (const path of Array.from(this.objects.keys())) {
      if (path.startsWith(prefix)) {
        this.objects.delete(path);
        deleted += 1;
      }
    }
    return deleted;
  }

  async deleteExpiredExports(cutoff: Date): Promise<number> {
    let deleted = 0;
    for (const [path, obj] of Array.from(this.objects.entries())) {
      if (obj.createdAt.getTime() <= cutoff.getTime()) {
        this.objects.delete(path);
        deleted += 1;
      }
    }
    return deleted;
  }
}
