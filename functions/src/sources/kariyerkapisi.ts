import { logger } from "firebase-functions";
import { fetchJson } from "../http.js";
import { pdfTexts } from "../pdf.js";
import type { RawIlan, ScanContext, Source } from "../types.js";

const API = "https://api.kariyerkapisi.gov.tr/api";
const SITE = "https://kariyerkapisi.gov.tr";

export interface KkListItem {
  guid: string;
  kurumAdi: string;
  birimAdi?: string;
  ilanBaslik: string;
  ilanTipi: number; // 1 = site içi başvuru, 2 = dış bağlantı
  basTarih: string;
  bitTarih: string;
  basvuruLinki?: string;
}

export interface KkDetail {
  ilanMetni: string;
  basvuruLinki?: string;
  eDevletServisURL?: string;
}

/** Alt ilan (unvan bazlı): KPSS puan türleri ve kontenjan illeri burada. */
export interface KkAltIlan {
  ilanMetni?: string;
  unvan?: string;
  kontenjanList?: { il?: string; kontenjan?: number }[];
}

/** Kariyer Kapısı ilan metni BBCode içerir: [b], [url=...]...[/url] */
export function stripBbcode(s: string): string {
  return s
    .replace(/\[url=([^\]]+)\]/gi, " $1 ")
    .replace(/\[\/?[a-z]+(=[^\]]*)?\]/gi, "")
    .replace(/\u00A0/g, " ");
}

export function extractPdfUrls(text: string): string[] {
  return [...new Set(text.match(/https?:\/\/[^\s\]\[]+?\.pdf/gi) ?? [])];
}

/** API Istanbul yerel saati (offsetsiz) döndürür; geçersizse null. */
function parseTr(iso: string | undefined): Date | null {
  const m = /(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso ?? "");
  if (!m) return null;
  const d = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4] - 3, +m[5]));
  return Number.isNaN(d.getTime()) ? null : d;
}

/** Saf dönüştürme: liste öğesi + detay (+ PDF metinleri) → RawIlan */
export function toRawIlan(
  item: KkListItem,
  detail: KkDetail,
  ekMetin = "",
  eksik = false,
  alt: KkAltIlan[] = [],
): RawIlan {
  const url =
    item.ilanTipi === 1 || !item.basvuruLinki
      ? `${SITE}/IlanDetay?i=${item.guid}`
      : item.basvuruLinki;
  return {
    kaynak: "kariyerkapisi",
    kaynakId: item.guid,
    kaynakUrl: url,
    kurumAdi: item.kurumAdi,
    pozisyon: item.ilanBaslik.replace(`${item.kurumAdi} - `, "").trim(),
    ilanTarihi: parseTr(item.basTarih) ?? new Date(),
    sonBasvuruTarihi: parseTr(item.bitTarih),
    illerHint: [...new Set(alt.flatMap((a) => (a.kontenjanList ?? []).map((k) => k.il ?? "").filter(Boolean)))],
    eksik,
    metin: [
      item.ilanBaslik,
      stripBbcode(detail.ilanMetni ?? ""),
      ...alt.map((a) => `${a.unvan ?? ""}\n${stripBbcode(a.ilanMetni ?? "")}`),
      ekMetin,
    ].join("\n"),
  };
}

const search = (il: string) =>
  fetchJson<KkListItem[]>(`${API}/ilan/SearchIlanPublic`, {
    method: "POST",
    headers: { "Content-Type": "application/json; charset=utf-8" },
    body: JSON.stringify({ krM_ID: 0, searchText: "", il, ilanTuru: "0" }),
  });

export const kariyerKapisi: Source = {
  name: "kariyerkapisi",
  async fetchIlanlar(ctx: ScanContext): Promise<RawIlan[]> {
    // il=0: tüm aktif ilanlar (il/puan türü metinden ve alt ilanlardan çıkarılır).
    const all = await search("0");
    const now = Date.now();
    const byGuid = new Map<string, KkListItem>();
    for (const i of all) byGuid.set(i.guid, i);

    // Süresi geçmişleri ele (sunucu elemiyor); sonra yalnızca taranmamışlar için detay çek.
    const active = [...byGuid.values()].filter((i) => {
      const bit = parseTr(i.bitTarih);
      return !bit || bit.getTime() >= now;
    });
    const fresh = await ctx.unknown("kariyerkapisi", active.map((i) => i.guid));

    const out: RawIlan[] = [];
    for (const item of active) {
      if (!fresh.has(item.guid)) continue;
      if (Date.now() > ctx.deadline) break;
      try {
        const detail = await fetchJson<KkDetail>(`${API}/ilan/GetIlanPreviewPublic`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ilanGuid: item.guid }),
        });
        const ek = await pdfTexts(extractPdfUrls(detail.ilanMetni ?? ""));
        // Alt ilan hatası ilanı düşürmez: ipucusuz (metinden il) işlenir.
        const alt = await fetchJson<KkAltIlan[]>(`${API}/altilan/GetAltIlanInfoByIlanIdPublic`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ilanGuid: item.guid }),
        }).catch((e) => {
          logger.warn("KK alt ilanlar alınamadı (ipucusuz işlenecek)", { guid: item.guid, error: String(e) });
          return [] as KkAltIlan[];
        });
        out.push(toRawIlan(item, detail, ek.text, ek.eksik, Array.isArray(alt) ? alt : []));
      } catch (e) {
        // Tek bir bozuk ilan tüm kaynağı düşürmesin; sonraki turda yeniden denenir.
        logger.warn("KK ilanı atlandı", { guid: item.guid, error: String(e) });
      }
    }
    return out;
  },
};
