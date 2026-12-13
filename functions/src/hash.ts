import { createHash } from "node:crypto";
import type { Kaynak } from "./types.js";

const TRACKING = /^(utm_|fbclid|gclid)/i;

export function normalizeUrl(raw: string): string {
  try {
    const u = new URL(raw);
    u.hash = "";
    u.hostname = u.hostname.toLowerCase();
    for (const k of [...u.searchParams.keys()]) if (TRACKING.test(k)) u.searchParams.delete(k);
    u.searchParams.sort();
    if (u.pathname.length > 1) u.pathname = u.pathname.replace(/\/+$/, "");
    return u.toString().replace(/\/$/, "");
  } catch {
    return raw.trim();
  }
}

/** Kaynak + kaynağın kendi kararlı kimliğinden ilan kimliği. */
export function ilanId(kaynak: Kaynak, kaynakId: string): string {
  return createHash("sha256").update(`${kaynak}|${kaynakId.trim()}`).digest("hex").slice(0, 40);
}
