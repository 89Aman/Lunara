import { randomUUID } from 'node:crypto';
import type { ChatMessage } from './types.js';

export interface ChatTurn {
  user: string;
  assistant: string;
  createdAt: string;
}

export interface ChatSession {
  id: string;
  userId: string;
  createdAt: string;
  updatedAt: string;
  expiresAt: string;
  turns: ChatTurn[];
}

export interface ChatSessionStoreOptions {
  maxTurns?: number;
  idleTtlMs?: number;
  now?: () => Date;
}

const DEFAULT_MAX_TURNS = 10;
const DEFAULT_IDLE_TTL_MS = 30 * 60 * 1000; // 30 minutes

/**
 * Ephemeral, user-scoped in-memory chat session store with idle TTL and turn cap.
 */
export class ChatSessionStore {
  private readonly sessions = new Map<string, ChatSession>();
  private readonly maxTurns: number;
  private readonly idleTtlMs: number;
  private readonly nowFn: () => Date;

  constructor(options?: ChatSessionStoreOptions) {
    this.maxTurns = options?.maxTurns ?? DEFAULT_MAX_TURNS;
    this.idleTtlMs = options?.idleTtlMs ?? DEFAULT_IDLE_TTL_MS;
    this.nowFn = options?.now ?? (() => new Date());
  }

  get maxTurnsPerSession(): number {
    return this.maxTurns;
  }

  createSession(userId: string): ChatSession {
    this.purgeExpired();
    const now = this.nowFn();
    const nowIso = now.toISOString();
    const expiresIso = new Date(now.getTime() + this.idleTtlMs).toISOString();
    const session: ChatSession = {
      id: randomUUID(),
      userId,
      createdAt: nowIso,
      updatedAt: nowIso,
      expiresAt: expiresIso,
      turns: []
    };
    this.sessions.set(session.id, session);
    return session;
  }

  getSession(userId: string, sessionId: string): ChatSession | null {
    const session = this.sessions.get(sessionId);
    if (!session || session.userId !== userId) {
      return null;
    }

    const nowMs = this.nowFn().getTime();
    if (Date.parse(session.expiresAt) <= nowMs) {
      this.sessions.delete(sessionId);
      return null;
    }

    return session;
  }

  appendTurn(userId: string, sessionId: string, userMessage: string, assistantMessage: string): ChatSession | null {
    const session = this.getSession(userId, sessionId);
    if (!session) {
      return null;
    }

    const now = this.nowFn();
    const nowIso = now.toISOString();
    session.turns.push({
      user: userMessage,
      assistant: assistantMessage,
      createdAt: nowIso
    });

    if (session.turns.length > this.maxTurns) {
      session.turns = session.turns.slice(session.turns.length - this.maxTurns);
    }

    session.updatedAt = nowIso;
    session.expiresAt = new Date(now.getTime() + this.idleTtlMs).toISOString();
    return session;
  }

  toChatMessages(session: ChatSession): ChatMessage[] {
    const messages: ChatMessage[] = [];
    for (const turn of session.turns) {
      messages.push({ role: 'user', content: turn.user });
      messages.push({ role: 'assistant', content: turn.assistant });
    }
    return messages;
  }

  clearUserSessions(userId: string): void {
    for (const [id, session] of this.sessions) {
      if (session.userId === userId) {
        this.sessions.delete(id);
      }
    }
  }

  private purgeExpired(): void {
    const nowMs = this.nowFn().getTime();
    for (const [id, session] of this.sessions) {
      if (Date.parse(session.expiresAt) <= nowMs) {
        this.sessions.delete(id);
      }
    }
  }
}
