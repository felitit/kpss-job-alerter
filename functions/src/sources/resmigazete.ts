import * as cheerio from "cheerio";
import { logger } from "firebase-functions";
import { normalize } from "../filter.js";
import { istanbulEndOfDay, istanbulStartOfDay, parseTrDate } from "../dates.js";
import { HttpError, UA, withRetry } from "../http.js";
import { pdfText } from "../pdf.js";
import type { RawIlan, ScanContext, Source } from "../types.js";

const BASE = "https://www.resmigazete.gov.tr/ilanlar/eskiilanlar";
const MAX_PDF_BYTES = 5 * 1024 * 1024;
const CONCURRENCY = 5;
const DAYS_BACK = 2; // bugün + dün

export interface RgEntry {
  n: number;
  pdfUrl: string;
  baslik: string;
}

/** Günlük indeksteki "Çeşitli İlanlar" bağlantısının gerçek (https) adresi; bulunamazsa null. */
export function parseCesitliIlanUrl(indexHtml: string): string | null {
  const $ = cheerio.load(indexHtml);
  let found: string | null = null;
  $("a").each((_, a) => {
    if (found || !normalize($(a).text()).includes("cesitli ilan")) return;
    const href = $(a).attr("href") ?? "";
    const main = /[?&]main=([^&]+)/i.exec(href)?.[1];
    const target = main ? decodeURIComponent(main) : href;
    if (/\.htm$/i.test(target)) found = target.replace(/^http:/i, "https:");
  });
  return found;
}

const pad = (n: number) => String(n).padStart(2, "0");

/** Sayfa windows-1254 kodlu. */
async function fetchWin1254(url: string): Promise<string> {
  return withRetry(`fetch ${url}`, async () => {
    const res = await fetch(url, {
      signal: AbortSignal.timeout(20000),
      headers: { "User-Agent": UA },
    });
    if (!res.ok) throw new HttpError(res.status, url);
    return new TextDecoder("windows-1254").decode(await res.arrayBuffer());
  });
}

/** "Çeşitli İlanlar" sayfasındaki PDF bağlantıları ve kurum başlıkları. */
export function parseIlanListPage(html: string, pageUrl: string): RgEntry[] {
  const $ = cheerio.load(html);
  const out: RgEntry[] = [];
  $("a[href$='.pdf']").each((_, a) => {
    const href = $(a).attr("href") ?? "";
    const n = Number(/-(\d+)\.pdf$/i.exec(href)?.[1]);
    if (!Number.isFinite(n)) return;
    out.push({
      n,
      pdfUrl: new URL(href, pageUrl).toString(),
      baslik: $(a).text().replace(/\s+/g, " ").trim(),
    });
  });
  return out;
}

const KURUM_SUFFIX: [RegExp, string][] = [
  [/ünden:?$/i, "ü"],
  [/ından:?$/i, "ı"],
  [/inden:?$/i, "i"],
  [/undan:?$/i, "u"],
  [/ndan:?$/i, "n"],
  [/nden:?$/i, "n"],
];

/** "Balıkesir Üniversitesi Rektörlüğünden:" → "Balıkesir Üniversitesi Rektörlüğü" */
export function kurumAdiFromBaslik(b: string): string {
  const t = b.replace(/\s+/g, " ").trim();
  for (const [re, rep] of KURUM_SUFFIX) if (re.test(t)) return t.replace(re, rep);
  return t.replace(/:$/, "");
}

/** Anahtar kelimeden SONRAKİ tarihler arasında en geç olanı (başvuru bitişi) döndürür. */
export function findSonBasvuru(text: string): Date | null {
  const t = text.replace(/\s+/g, " ");
  const re = /(son\s+ba[sş]vuru|ba[sş]vuru\s+s[uü]resi|sona\s+erecek|sona\s+erer|ba[sş]vurular)/gi;
  let best: Date | null = null;
  for (let m = re.exec(t); m; m = re.exec(t)) {
    const win = t.slice(m.index, m.index + 160);
    const dateRe = /\d{1,2}[./]\d{1,2}[./]\d{4}/g;
    for (let dm = dateRe.exec(win); dm; dm = dateRe.exec(win)) {
      const d = parseTrDate(dm[0]);
      if (!d) continue;
      const cand = istanbulEndOfDay(...d);
      if (!best || cand > best) best = cand;
    }
  }
  return best;
}

export function findPozisyon(text: string): string {
  const lines = text
    .split(/\n+/)
    .map((l) => l.replace(/\s+/g, " ").trim())
    .filter(Boolean)
    .slice(0, 15);
  const hit = lines.find((l) => /(ilan|duyuru)/.test(normalize(l)) && l.length >= 8 && l.length <= 120);
  return hit ?? "Personel alımı";
}

export function toRawIlan(entry: RgEntry, dayKey: string, date: [number, number, number], text: string): RawIlan {
  return {
    kaynak: "resmigazete",
    kaynakId: `${dayKey}-4-${entry.n}`,
    kaynakUrl: entry.pdfUrl,
    kurumAdi: kurumAdiFromBaslik(entry.baslik),
    pozisyon: findPozisyon(text),
    ilanTarihi: istanbulStartOfDay(...date),
    sonBasvuruTarihi: findSonBasvuru(text),
    metin: `${entry.baslik}\n${text}`,
  };
}

async function inBatches<T, R>(items: T[], size: number, fn: (x: T) => Promise<R>): Promise<R[]> {
  const out: R[] = [];
  for (let i = 0; i < items.length; i += size) out.push(...(await Promise.all(items.slice(i, i + size).map(fn))));
  return out;
}

export const resmiGazete: Source = {
  name: "resmigazete",
  async fetchIlanlar(ctx: ScanContext): Promise<RawIlan[]> {
    const out: RawIlan[] = [];
    let anyDayOk = false;
    let lastErr: unknown;
    for (let back = 0; back < DAYS_BACK; back++) {
      const d = new Date(Date.now() + 3 * 3600_000 - back * 86400_000); // İstanbul günü
      const [y, m, day] = [d.getUTCFullYear(), d.getUTCMonth() + 1, d.getUTCDate()];
      const dayKey = `${y}${pad(m)}${pad(day)}`;
      // Bölüm numarası sabit kodlanmaz: indeksteki bağlantı metninden bulunur (yedek: -4).
      let pageUrl = `${BASE}/${y}/${pad(m)}/${dayKey}-4.htm`;
      let fromIndex = false;
      try {
        const idx = await fetchWin1254(`https://www.resmigazete.gov.tr/eskiler/${y}/${pad(m)}/${dayKey}.htm`);
        const u = parseCesitliIlanUrl(idx);
        if (u) {
          pageUrl = u;
          fromIndex = true;
        }
      } catch (e) {
        logger.warn("Resmî Gazete indeksi alınamadı, -4 varsayılıyor", { error: String(e) });
      }
      let entries: RgEntry[];
      try {
        entries = parseIlanListPage(await fetchWin1254(pageUrl), pageUrl);
        anyDayOk = true;
      } catch (e) {
        // İndeks bağlantı verdiği halde sayfa yoksa yapı değişmiş demektir (hata); yalnızca yedek adres 404 ise "ilan yok".
        if (e instanceof HttpError && e.status === 404 && !fromIndex) anyDayOk = true;
        else lastErr = e;
        logger.warn("Resmî Gazete ilan sayfası alınamadı", { pageUrl, error: String(e) });
        continue;
      }
      const unknown = await ctx.unknown("resmigazete", entries.map((en) => `${dayKey}-4-${en.n}`));
      const fresh = entries.filter((en) => unknown.has(`${dayKey}-4-${en.n}`));
      const rows = await inBatches(fresh, CONCURRENCY, async (en) => {
        if (Date.now() > ctx.deadline) return null; // süre doldu: kalanlar sonraki turda
        try {
          return toRawIlan(en, dayKey, [y, m, day], await pdfText(en.pdfUrl, MAX_PDF_BYTES));
        } catch (e) {
          // Çok büyük PDF: yalnızca başlıkla değerlendir.
          if (e instanceof HttpError && e.status === 413) return toRawIlan(en, dayKey, [y, m, day], "");
          logger.warn("PDF atlandı (sonraki turda yeniden denenecek)", { url: en.pdfUrl, error: String(e) });
          return null;
        }
      });
      for (const r of rows) if (r) out.push(r);
    }
    if (!anyDayOk && lastErr) throw lastErr;
    return out;
  },
};
