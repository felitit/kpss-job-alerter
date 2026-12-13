import { logger } from "firebase-functions";
import { HttpError, UA, withRetry } from "./http.js";

const MAX_PDFS = 4;
const MAX_BYTES = 8 * 1024 * 1024;

/** Yalnızca https ve *.gov.tr; ilan metninden gelen rastgele adreslere istek atılmaz. */
export function isAllowedPdfUrl(u: string): boolean {
  try {
    const x = new URL(u);
    return x.protocol === "https:" && (x.hostname === "gov.tr" || x.hostname.endsWith(".gov.tr"));
  } catch {
    return false;
  }
}

export async function pdfText(url: string, maxBytes = MAX_BYTES): Promise<string> {
  const buf = await withRetry(`pdf ${url}`, async () => {
    const res = await fetch(url, { signal: AbortSignal.timeout(30000), headers: { "User-Agent": UA } });
    if (!res.ok) throw new HttpError(res.status, url);
    const len = Number(res.headers.get("content-length") ?? 0);
    if (len > maxBytes) throw new HttpError(413, url);
    const ab = await res.arrayBuffer();
    if (ab.byteLength > maxBytes) throw new HttpError(413, url);
    return new Uint8Array(ab);
  }, { tries: 2 });
  const { extractText, getDocumentProxy } = await import("unpdf");
  const pdf = await getDocumentProxy(buf, { verbosity: 0 });
  if (pdf.numPages > 60) throw new HttpError(413, url);
  const { text } = await extractText(pdf, { mergePages: true });
  return text;
}

/** Ekli PDF'lerin metni; okunamayan/atlanan olursa `eksik: true`. */
export async function pdfTexts(urls: string[]): Promise<{ text: string; eksik: boolean }> {
  const parts: string[] = [];
  let eksik = false;
  const allowed = urls.filter(isAllowedPdfUrl);
  if (allowed.length < urls.length || allowed.length > MAX_PDFS) eksik = true;
  for (const u of allowed.slice(0, MAX_PDFS)) {
    try {
      parts.push(await pdfText(u));
    } catch (e) {
      eksik = true;
      logger.warn("PDF okunamadı", { url: u, error: String(e) });
    }
  }
  return { text: parts.join("\n"), eksik };
}
