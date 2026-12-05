const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export interface AuthAdminClient {
  deleteUser(userId: string): Promise<void>;
}

export class SupabaseAuthAdminClient implements AuthAdminClient {
  private readonly baseUrl: string;
  private readonly serviceRoleKey: string;

  constructor(options: { supabaseUrl: string; serviceRoleKey: string }) {
    this.baseUrl = options.supabaseUrl.replace(/\/+$/, '');
    this.serviceRoleKey = options.serviceRoleKey;
  }

  async deleteUser(userId: string): Promise<void> {
    if (!UUID_REGEX.test(userId)) {
      throw new Error('User ID must be a valid UUID');
    }

    const url = `${this.baseUrl}/auth/v1/admin/users/${encodeURIComponent(userId)}`;
    const response = await fetch(url, {
      method: 'DELETE',
      headers: {
        Authorization: `Bearer ${this.serviceRoleKey}`,
        apikey: this.serviceRoleKey
      }
    });

    // 404 is treated as idempotent success when retrying a partially completed deletion.
    if (response.status === 404 || response.ok) {
      return;
    }

    throw new Error(`Supabase Admin user deletion failed with status ${response.status}`);
  }
}

export class InMemoryAuthAdminClient implements AuthAdminClient {
  public readonly deletedUserIds = new Set<string>();
  public failNextDeleteForUser = new Set<string>();

  async deleteUser(userId: string): Promise<void> {
    if (this.failNextDeleteForUser.has(userId)) {
      this.failNextDeleteForUser.delete(userId);
      throw new Error('Simulated auth admin deletion failure');
    }
    this.deletedUserIds.add(userId);
  }
}
