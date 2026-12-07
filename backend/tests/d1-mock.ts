import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";

/**
 * Lightweight D1Database adapter backed by Node 22's built-in `node:sqlite`.
 * Executes real SQL migrations and parameterized queries in local unit tests.
 */
export function createSqliteD1Mock(): { db: D1Database; raw: DatabaseSync } {
  const sqlite = new DatabaseSync(":memory:");

  const createStatement = (sql: string, boundParams: unknown[] = []) => {
    const stmt = {
      bind(...values: unknown[]) {
        return createStatement(sql, values);
      },
      async first<T = unknown>(colName?: string): Promise<T | null> {
        const prepared = sqlite.prepare(sql);
        const row = prepared.get(...(boundParams as never[])) as Record<string, unknown> | undefined;
        if (!row) return null;
        if (colName) return (row[colName] as T) ?? null;
        return row as T;
      },
      async all<T = unknown>(): Promise<D1Result<T>> {
        const prepared = sqlite.prepare(sql);
        const rows = prepared.all(...(boundParams as never[])) as T[];
        return {
          results: rows,
          success: true,
          meta: {
            duration: 0,
            size_after: 0,
            rows_read: rows.length,
            rows_written: 0,
            last_row_id: 0,
            changed_db: false,
            changes: 0,
          },
        };
      },
      async run(): Promise<D1Result<unknown>> {
        const prepared = sqlite.prepare(sql);
        const info = prepared.run(...(boundParams as never[]));
        return {
          results: [],
          success: true,
          meta: {
            duration: 0,
            size_after: 0,
            rows_read: 0,
            rows_written: Number(info.changes ?? 0),
            last_row_id: Number(info.lastInsertRowid ?? 0),
            changed_db: Number(info.changes ?? 0) > 0,
            changes: Number(info.changes ?? 0),
          },
        };
      },
      async raw<T = unknown[]>(): Promise<T[]> {
        const prepared = sqlite.prepare(sql);
        return prepared.all(...(boundParams as never[])) as unknown as T[];
      },
    };
    return stmt as unknown as D1PreparedStatement;
  };

  const d1 = {
    prepare(query: string) {
      return createStatement(query);
    },
    async exec(query: string) {
      sqlite.exec(query);
      return { count: 1, duration: 0 };
    },
    async batch(statements: D1PreparedStatement[]) {
      const results = [];
      for (const s of statements) {
        results.push(await s.all());
      }
      return results;
    },
    async dump() {
      return new ArrayBuffer(0);
    },
  } as unknown as D1Database;

  return { db: d1, raw: sqlite };
}

export function applyMigrations(sqlite: DatabaseSync): void {
  const m1 = readFileSync(resolve(process.cwd(), "migrations/0001_initial_schema.sql"), "utf8");
  const m2 = readFileSync(resolve(process.cwd(), "migrations/0002_seed_rasht_neighborhoods.sql"), "utf8");
  const m3 = readFileSync(resolve(process.cwd(), "migrations/0003_ingestion_pipeline.sql"), "utf8");
  const m4 = readFileSync(resolve(process.cwd(), "migrations/0004_user_features_notifications.sql"), "utf8");
  sqlite.exec(m1);
  sqlite.exec(m2);
  sqlite.exec(m3);
  sqlite.exec(m4);
}
