import type { Auth } from 'firebase-admin/auth';
import type { AuthAdminClient } from './auth-admin.js';

const SAFE_UID_REGEX = /^[A-Za-z0-9:_-]{1,128}$/;

/**
 * AuthAdminClient implementation backed by Firebase Admin Auth.
 */
export class FirebaseAuthAdminClient implements AuthAdminClient {
  private readonly auth: Auth;

  constructor(auth: Auth) {
    this.auth = auth;
  }

  async deleteUser(userId: string): Promise<void> {
    if (!SAFE_UID_REGEX.test(userId)) {
      throw new Error('User ID must be a valid Firebase UID');
    }

    try {
      await this.auth.deleteUser(userId);
    } catch (error) {
      const code = (error as { code?: string } | null)?.code;
      // Treat auth/user-not-found as idempotent success when retrying cleanup.
      if (code === 'auth/user-not-found') {
        return;
      }
      throw error;
    }
  }
}
