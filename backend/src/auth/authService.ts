import { normalizePersianDigits } from "../utils/persian.js";
import { generateRandomHex, hashPassword, needsPasswordRehash, sha256Hex, verifyPassword } from "./crypto.js";

const ACCESS_TTL_MS = 7 * 24 * 60 * 60 * 1000;
const REFRESH_TTL_MS = 30 * 24 * 60 * 60 * 1000;

export interface AuthUserDto {
  id: string;
  identifier: string;
  identifierType: "phone" | "email";
  displayName: string;
  contactPhone: string | null;
  createdAt: string;
}

export interface AuthSessionDto {
  accessToken: string;
  refreshToken: string;
  expiresAt: string;
  user: AuthUserDto;
}

export class AuthError extends Error {
  constructor(
    public readonly code: string,
    message: string,
    public readonly status: number
  ) {
    super(message);
    this.name = "AuthError";
  }
}

export function normalizeIdentifier(raw: string): {
  identifier: string;
  identifierType: "phone" | "email";
} {
  const ascii = normalizePersianDigits(raw.trim()).toLowerCase();
  if (ascii.includes("@")) {
    return { identifier: ascii, identifierType: "email" };
  }
  const digits = ascii.replace(/[^\d]/g, "");
  const normalizedPhone = digits.startsWith("98") && digits.length === 12 ? `0${digits.slice(2)}` : digits;
  return { identifier: normalizedPhone, identifierType: "phone" };
}

export class AuthService {
  constructor(private readonly db: D1Database) {}

  async register(params: {
    identifier: string;
    password: string;
    displayName: string;
    nowMs?: number;
  }): Promise<AuthSessionDto> {
    const nowMs = params.nowMs ?? Date.now();
    const nowIso = new Date(nowMs).toISOString();
    const { identifier, identifierType } = normalizeIdentifier(params.identifier);

    if (!identifier || (identifierType === "phone" && !/^09\d{9}$/.test(identifier))) {
      throw new AuthError("INVALID_IDENTIFIER", "شماره موبایل یا ایمیل معتبر نیست.", 400);
    }

    const existing = await this.db
      .prepare("SELECT id FROM users WHERE identifier = ? LIMIT 1")
      .bind(identifier)
      .first<{ id: string }>();

    if (existing) {
      throw new AuthError("ACCOUNT_EXISTS", "حسابی با این شماره یا ایمیل قبلاً ثبت شده است.", 409);
    }

    const userId = `usr_${generateRandomHex(12)}`;
    const salt = generateRandomHex(16);
    const pwdHash = await hashPassword(params.password, salt);
    const contactPhone = identifierType === "phone" ? identifier : null;

    await this.db
      .prepare(
        `INSERT INTO users (id, identifier, identifier_type, password_hash, password_salt, display_name, contact_phone, created_at, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
      )
      .bind(userId, identifier, identifierType, pwdHash, salt, params.displayName.trim(), contactPhone, nowIso, nowIso)
      .run();

    await this.db
      .prepare(
        `INSERT OR IGNORE INTO notification_preferences (user_id, updated_at)
         VALUES (?, ?)`
      )
      .bind(userId, nowIso)
      .run();

    return this.createSession(
      {
        id: userId,
        identifier,
        identifierType,
        displayName: params.displayName.trim(),
        contactPhone,
        createdAt: nowIso,
      },
      nowMs
    );
  }

  async login(params: {
    identifier: string;
    password: string;
    nowMs?: number;
  }): Promise<AuthSessionDto> {
    const nowMs = params.nowMs ?? Date.now();
    const { identifier } = normalizeIdentifier(params.identifier);

    const row = await this.db
      .prepare(
        `SELECT id, identifier, identifier_type, password_hash, password_salt, display_name, contact_phone, created_at
         FROM users WHERE identifier = ? LIMIT 1`
      )
      .bind(identifier)
      .first<{
        id: string;
        identifier: string;
        identifier_type: "phone" | "email";
        password_hash: string;
        password_salt: string;
        display_name: string;
        contact_phone: string | null;
        created_at: string;
      }>();

    if (!row) {
      throw new AuthError("INVALID_CREDENTIALS", "نام کاربری یا رمز عبور اشتباه است.", 401);
    }

    const valid = await verifyPassword(params.password, row.password_salt, row.password_hash);
    if (!valid) {
      throw new AuthError("INVALID_CREDENTIALS", "نام کاربری یا رمز عبور اشتباه است.", 401);
    }

    if (needsPasswordRehash(row.password_hash)) {
      const upgradedHash = await hashPassword(params.password, row.password_salt);
      await this.db
        .prepare("UPDATE users SET password_hash = ?, updated_at = ? WHERE id = ?")
        .bind(upgradedHash, new Date(nowMs).toISOString(), row.id)
        .run();
    }

    return this.createSession(
      {
        id: row.id,
        identifier: row.identifier,
        identifierType: row.identifier_type,
        displayName: row.display_name,
        contactPhone: row.contact_phone,
        createdAt: row.created_at,
      },
      nowMs
    );
  }

  async authenticateAccessToken(
    accessToken: string,
    nowMs = Date.now()
  ): Promise<{ userId: string; sessionId: string; user: AuthUserDto } | null> {
    const tokenHash = await sha256Hex(accessToken);
    const nowIso = new Date(nowMs).toISOString();

    const row = await this.db
      .prepare(
        `SELECT s.id AS session_id, s.expires_at, s.revoked_at,
                u.id AS user_id, u.identifier, u.identifier_type, u.display_name, u.contact_phone, u.created_at
         FROM user_sessions s
         INNER JOIN users u ON u.id = s.user_id
         WHERE s.token_hash = ?
         LIMIT 1`
      )
      .bind(tokenHash)
      .first<{
        session_id: string;
        expires_at: string;
        revoked_at: string | null;
        user_id: string;
        identifier: string;
        identifier_type: "phone" | "email";
        display_name: string;
        contact_phone: string | null;
        created_at: string;
      }>();

    if (!row || row.revoked_at !== null || row.expires_at <= nowIso) {
      return null;
    }

    return {
      userId: row.user_id,
      sessionId: row.session_id,
      user: {
        id: row.user_id,
        identifier: row.identifier,
        identifierType: row.identifier_type,
        displayName: row.display_name,
        contactPhone: row.contact_phone,
        createdAt: row.created_at,
      },
    };
  }

  async refreshSession(refreshToken: string, nowMs = Date.now()): Promise<AuthSessionDto> {
    const refreshHash = await sha256Hex(refreshToken);
    const nowIso = new Date(nowMs).toISOString();

    const row = await this.db
      .prepare(
        `SELECT s.id AS session_id, s.refresh_expires_at, s.revoked_at,
                u.id AS user_id, u.identifier, u.identifier_type, u.display_name, u.contact_phone, u.created_at
         FROM user_sessions s
         INNER JOIN users u ON u.id = s.user_id
         WHERE s.refresh_token_hash = ?
         LIMIT 1`
      )
      .bind(refreshHash)
      .first<{
        session_id: string;
        refresh_expires_at: string;
        revoked_at: string | null;
        user_id: string;
        identifier: string;
        identifier_type: "phone" | "email";
        display_name: string;
        contact_phone: string | null;
        created_at: string;
      }>();

    if (!row) {
      throw new AuthError("INVALID_SESSION", "نشست کاربری منقضی یا نامعتبر است.", 401);
    }

    if (row.revoked_at !== null) {
      // Refresh token reuse detected: revoke all active sessions for this user.
      await this.db
        .prepare("UPDATE user_sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL")
        .bind(nowIso, row.user_id)
        .run();
      throw new AuthError("INVALID_SESSION", "نشست کاربری منقضی یا نامعتبر است.", 401);
    }

    if (row.refresh_expires_at <= nowIso) {
      throw new AuthError("INVALID_SESSION", "نشست کاربری منقضی یا نامعتبر است.", 401);
    }

    // Rotate session (prevent session fixation)
    await this.db
      .prepare("UPDATE user_sessions SET revoked_at = ? WHERE id = ?")
      .bind(nowIso, row.session_id)
      .run();

    return this.createSession(
      {
        id: row.user_id,
        identifier: row.identifier,
        identifierType: row.identifier_type,
        displayName: row.display_name,
        contactPhone: row.contact_phone,
        createdAt: row.created_at,
      },
      nowMs
    );
  }

  async logoutSession(sessionId: string, nowMs = Date.now()): Promise<void> {
    await this.db
      .prepare("UPDATE user_sessions SET revoked_at = ? WHERE id = ?")
      .bind(new Date(nowMs).toISOString(), sessionId)
      .run();
  }

  async deleteAccount(userId: string): Promise<void> {
    await this.db.prepare("DELETE FROM users WHERE id = ?").bind(userId).run();
  }

  private async createSession(user: AuthUserDto, nowMs: number): Promise<AuthSessionDto> {
    const sessionId = `ses_${generateRandomHex(12)}`;
    const accessToken = generateRandomHex(32);
    const refreshToken = generateRandomHex(32);
    const tokenHash = await sha256Hex(accessToken);
    const refreshHash = await sha256Hex(refreshToken);
    const nowIso = new Date(nowMs).toISOString();
    const expiresAt = new Date(nowMs + ACCESS_TTL_MS).toISOString();
    const refreshExpiresAt = new Date(nowMs + REFRESH_TTL_MS).toISOString();

    await this.db
      .prepare(
        `INSERT INTO user_sessions (id, user_id, token_hash, refresh_token_hash, expires_at, refresh_expires_at, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?)`
      )
      .bind(sessionId, user.id, tokenHash, refreshHash, expiresAt, refreshExpiresAt, nowIso)
      .run();

    return {
      accessToken,
      refreshToken,
      expiresAt,
      user,
    };
  }
}
