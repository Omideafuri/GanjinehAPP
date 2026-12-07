export function getMinutesInTimezone(nowMs: number, timeZone: string): number {
  try {
    const formatter = new Intl.DateTimeFormat("en-GB", {
      timeZone,
      hour: "2-digit",
      minute: "2-digit",
      hour12: false,
    });
    const parts = formatter.formatToParts(new Date(nowMs));
    const hour = Number.parseInt(parts.find((p) => p.type === "hour")?.value ?? "0", 10) % 24;
    const minute = Number.parseInt(parts.find((p) => p.type === "minute")?.value ?? "0", 10);
    return hour * 60 + minute;
  } catch {
    // Fallback to UTC if invalid timezone string
    const d = new Date(nowMs);
    return d.getUTCHours() * 60 + d.getUTCMinutes();
  }
}

export function parseHhmmMinutes(hhmm: string): number {
  const [hStr, mStr] = hhmm.split(":");
  const h = Number.parseInt(hStr ?? "0", 10);
  const m = Number.parseInt(mStr ?? "0", 10);
  return h * 60 + m;
}

export function isWithinQuietHours(
  nowMs: number,
  startHhmm: string,
  endHhmm: string,
  timeZone: string
): boolean {
  const current = getMinutesInTimezone(nowMs, timeZone);
  const start = parseHhmmMinutes(startHhmm);
  const end = parseHhmmMinutes(endHhmm);

  if (start === end) return false;
  if (start < end) {
    return current >= start && current < end;
  }
  // Overnight window (e.g. 23:00 -> 08:00)
  return current >= start || current < end;
}

export function computeNextAttemptAfterQuietHours(
  nowMs: number,
  endHhmm: string,
  timeZone: string
): string {
  const current = getMinutesInTimezone(nowMs, timeZone);
  const end = parseHhmmMinutes(endHhmm);
  let diffMinutes = end - current;
  if (diffMinutes <= 0) {
    diffMinutes += 24 * 60;
  }
  return new Date(nowMs + diffMinutes * 60_000).toISOString();
}
