export const SECURITY_HEADERS: Record<string, string> = {
  "Content-Type": "application/json; charset=utf-8",
  "X-Content-Type-Options": "nosniff",
  "X-Frame-Options": "DENY",
  "Referrer-Policy": "no-referrer",
};

export function jsonOk<T>(
  data: T,
  status = 200,
  extraHeaders: Record<string, string> = {},
  meta?: Record<string, unknown>
): Response {
  const body = meta ? { ok: true, data, meta } : { ok: true, data };
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...SECURITY_HEADERS,
      ...extraHeaders,
    },
  });
}

export function jsonError(
  code: string,
  message: string,
  status: number,
  extraHeaders: Record<string, string> = {},
  details?: unknown
): Response {
  const errorObj: Record<string, unknown> = { code, message };
  if (details !== undefined) {
    errorObj.details = details;
  }
  return new Response(JSON.stringify({ ok: false, error: errorObj }), {
    status,
    headers: {
      ...SECURITY_HEADERS,
      "Cache-Control": "no-store",
      ...extraHeaders,
    },
  });
}
