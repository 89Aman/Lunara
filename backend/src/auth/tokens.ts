import { createHash, randomBytes } from 'node:crypto';

export interface GeneratedInviteToken {
  rawToken: string;
  digest: Buffer;
}

/**
 * Generates a cryptographically random 256-bit invite token and its SHA-256 digest.
 */
export function generateInviteToken(): GeneratedInviteToken {
  const bytes = randomBytes(32);
  const rawToken = bytes.toString('base64url');
  const digest = hashInviteToken(rawToken);
  return { rawToken, digest };
}

export function hashInviteToken(rawToken: string): Buffer {
  return createHash('sha256').update(rawToken, 'utf8').digest();
}
