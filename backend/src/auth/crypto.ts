const PBKDF2_ITERATIONS = 100_000;
const HASH_PREFIX = "pbkdf2_sha256";

function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function hexToBytes(hex: string): Uint8Array {
  const bytes = new Uint8Array(hex.length / 2);
  for (let i = 0; i < hex.length; i += 2) {
    bytes[i / 2] = Number.parseInt(hex.slice(i, i + 2), 16);
  }
  return bytes;
}

export function generateRandomHex(byteLength = 32): string {
  const bytes = new Uint8Array(byteLength);
  crypto.getRandomValues(bytes);
  return bytesToHex(bytes);
}

export async function sha256Hex(input: string): Promise<string> {
  const encoded = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", encoded);
  return bytesToHex(new Uint8Array(digest));
}

export async function derivePbkdf2Hex(
  password: string,
  saltHex: string,
  iterations = PBKDF2_ITERATIONS
): Promise<string> {
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(password),
    { name: "PBKDF2" },
    false,
    ["deriveBits"]
  );
  const saltBytes = hexToBytes(saltHex);
  const derived = await crypto.subtle.deriveBits(
    {
      name: "PBKDF2",
      salt: saltBytes as unknown as BufferSource,
      iterations,
      hash: "SHA-256",
    },
    keyMaterial,
    256
  );
  return bytesToHex(new Uint8Array(derived));
}

export async function hashPassword(password: string, saltHex: string): Promise<string> {
  const hex = await derivePbkdf2Hex(password, saltHex, PBKDF2_ITERATIONS);
  return `${HASH_PREFIX}:${PBKDF2_ITERATIONS}:${hex}`;
}

export function needsPasswordRehash(storedHash: string): boolean {
  return !storedHash.startsWith(`${HASH_PREFIX}:${PBKDF2_ITERATIONS}:`);
}

export async function verifyPassword(
  password: string,
  saltHex: string,
  expectedHash: string
): Promise<boolean> {
  let iterations = PBKDF2_ITERATIONS;
  let expectedHex = expectedHash;
  if (expectedHash.startsWith(`${HASH_PREFIX}:`)) {
    const parts = expectedHash.split(":");
    if (parts.length !== 3) return false;
    const parsedIter = Number.parseInt(parts[1], 10);
    if (!Number.isFinite(parsedIter) || parsedIter < 10_000 || parsedIter > 1_000_000) {
      return false;
    }
    iterations = parsedIter;
    expectedHex = parts[2];
  }

  const actualHashHex = await derivePbkdf2Hex(password, saltHex, iterations);
  if (actualHashHex.length !== expectedHex.length) return false;
  let diff = 0;
  for (let i = 0; i < actualHashHex.length; i++) {
    diff |= actualHashHex.charCodeAt(i) ^ expectedHex.charCodeAt(i);
  }
  return diff === 0;
}
