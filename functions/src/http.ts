import { logger } from "firebase-functions";

// Bazı kamu siteleri bot benzeri User-Agent'ları zaman aşımına uğratıyor (Resmî Gazete); tarayıcı UA'sı gerekli.
export const UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";

export const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** Üstel geri çekilmeli yeniden deneme. */
export class HttpError extends Error {
  constructor(public status: number, url: string) {
    super(`HTTP ${status} ${url}`);
  }
}

const retryable = (e: unknown) => !(e instanceof HttpError) || e.status === 429 || e.status >= 500;

export async function withRetry<T>(
  label: string,
  fn: () => Promise<T>,
  { tries = 3, baseMs = 1000 }: { tries?: number; baseMs?: number } = {},
): Promise<T> {
  let lastErr: unknown;
  for (let i = 1; i <= tries; i++) {
    try {
      return await fn();
    } catch (e) {
      lastErr = e;
      if (!retryable(e)) throw e;
      logger.warn(`${label}: deneme ${i}/${tries} başarısız`, { error: String(e) });
      if (i < tries) await sleep(baseMs * 2 ** (i - 1));
    }
  }
  throw lastErr;
}

export interface FetchOpts {
  method?: "GET" | "POST";
  headers?: Record<string, string>;
  body?: string;
  timeoutMs?: number;
}

export async function fetchText(url: string, opts: FetchOpts = {}): Promise<string> {
  return withRetry(`fetch ${url}`, async () => {
    const res = await fetch(url, {
      method: opts.method ?? "GET",
      headers: { "User-Agent": UA, "Accept-Language": "tr-TR,tr;q=0.9", ...opts.headers },
      body: opts.body,
      signal: AbortSignal.timeout(opts.timeoutMs ?? 20000),
    });
    if (!res.ok) throw new HttpError(res.status, url);
    return await res.text();
  });
}

export async function fetchJson<T>(url: string, opts: FetchOpts = {}): Promise<T> {
  const text = await fetchText(url, {
    ...opts,
    headers: { Accept: "application/json", ...opts.headers },
  });
  return JSON.parse(text) as T;
}
