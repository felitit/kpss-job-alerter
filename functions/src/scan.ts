import { logger } from "firebase-functions";
import { Timestamp, type Firestore } from "firebase-admin/firestore";
import { analyze, type AnalyzeResult } from "./analyze.js";
import { normalize } from "./filter.js";
import { ilanId } from "./hash.js";
import type { RawIlan, ScanContext, Source, SourceReport } from "./types.js";

const ALREADY_EXISTS = 6;

/** Metnin başı genelde şablon başlıktır; `kpss` / P-kodu geçen yerin çevresinden özet çıkarır (yoksa ilk `max` karakter). */
export function ozetle(metin: string, max = 400): string {
  const t = metin.replace(/\s+/g, " ").trim();
  if (t.length <= max) return t;
  const n = normalize(t);
  const kpss = n.indexOf("kpss");
  const center = kpss >= 0 ? kpss : Math.max(0, n.search(/(?<![a-z0-9])p\s*-?\s*\d{1,3}(?!\d)/));
  const start = Math.max(0, Math.min(center - 80, t.length - max));
  const end = Math.min(t.length, start + max);
  return `${start > 0 ? "…" : ""}${t.slice(start, end).trim()}${end < t.length ? "…" : ""}`;
}

/** Görüntü adı: tek il → adı; "genel" → "Türkiye geneli"; çoksa "N il". */
export function ilEtiketi(a: Pick<AnalyzeResult, "iller" | "ilKodlari">): string {
  if (a.ilKodlari.length === 1) return a.ilKodlari[0] === "genel" ? "Türkiye geneli" : a.iller[0];
  return `${a.iller.length} il`;
}

export function analyzeIlan(i: RawIlan): AnalyzeResult {
  const a = analyze({ metin: i.metin, kurumAdi: i.kurumAdi, pozisyon: i.pozisyon, illerHint: i.illerHint });
  return i.eslesmeyiZorla ? { ...a, qualifies: true } : a;
}

function toDoc(i: RawIlan, a: AnalyzeResult) {
  return {
    kurumAdi: i.kurumAdi,
    pozisyon: i.pozisyon,
    ilanTarihi: Timestamp.fromDate(i.ilanTarihi),
    sonBasvuruTarihi: i.sonBasvuruTarihi ? Timestamp.fromDate(i.sonBasvuruTarihi) : null,
    ozetSartlar: ozetle(i.metin),
    kaynakUrl: i.kaynakUrl,
    kaynak: i.kaynak,
    il: ilEtiketi(a),
    iller: a.iller,
    ilKodlari: a.ilKodlari,
    puanTurleri: a.puanTurleri,
    createdAt: Timestamp.now(),
  };
}

/** Doküman zaten varsa create() ALREADY_EXISTS ile döner: atomik mükerrer engelleme. */
export async function saveIfNew(db: Firestore, ilan: RawIlan, a: AnalyzeResult = analyzeIlan(ilan)): Promise<boolean> {
  try {
    await db.collection("ilanlar").doc(ilanId(ilan.kaynak, ilan.kaynakId)).create(toDoc(ilan, a));
    return true;
  } catch (e) {
    if ((e as { code?: number }).code === ALREADY_EXISTS) return false;
    throw e;
  }
}

/** Kaynakları bağımsız çalıştırır; biri çökse de diğerleri devam eder. */
export async function runScan(db: Firestore | null, sources: Source[]): Promise<SourceReport[]> {
  const ctx: ScanContext = {
    deadline: Date.now() + 420_000,
    unknown: async (kaynak, ids) => {
      if (!db) return new Set(ids);
      const out = new Set(ids);
      for (let i = 0; i < ids.length; i += 300) {
        const chunk = ids.slice(i, i + 300);
        const snaps = await db.getAll(...chunk.map((id) => db.collection("taranan").doc(ilanId(kaynak, id))));
        snaps.forEach((s, j) => s.exists && out.delete(chunk[j]));
      }
      return out;
    },
  };
  const settled = await Promise.allSettled(sources.map((s) => s.fetchIlanlar(ctx)));
  const reports: SourceReport[] = [];

  for (let n = 0; n < sources.length; n++) {
    const kaynak = sources[n].name;
    const r = settled[n];
    if (r.status === "rejected") {
      logger.error(`Kaynak başarısız: ${kaynak}`, { error: String(r.reason) });
      reports.push({ kaynak, ok: false, fetched: 0, matched: 0, created: 0, error: String(r.reason) });
      continue;
    }
    let matched = 0;
    let created = 0;
    let error: string | undefined;
    for (const ilan of r.value) {
      try {
        const a = analyzeIlan(ilan);
        if (a.qualifies) {
          matched++;
          if (!db) {
            logger.info("[dry-run] eşleşen ilan", {
              kurum: ilan.kurumAdi,
              pozisyon: ilan.pozisyon,
              il: ilEtiketi(a),
              iller: a.iller,
              puanTurleri: a.puanTurleri,
              url: ilan.kaynakUrl,
            });
          } else if (await saveIfNew(db, ilan, a)) created++;
        }
        // Eşleşse de eşleşmese de "tarandı" işaretle: sonraki turda yeniden indirilmez.
        if (db && (!ilan.eksik || a.qualifies)) {
          await db.collection("taranan").doc(ilanId(ilan.kaynak, ilan.kaynakId)).set({ at: Timestamp.now(), kaynak: ilan.kaynak });
        }
      } catch (e) {
        error = String(e);
        logger.error("İlan kaydedilemedi", { url: ilan.kaynakUrl, error });
      }
    }
    reports.push({ kaynak, ok: !error, fetched: r.value.length, matched, created, ...(error ? { error } : {}) });
  }
  logger.info("Tarama tamamlandı", { reports });
  return reports;
}
