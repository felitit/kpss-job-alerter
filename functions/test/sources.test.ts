import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { analyze } from "../src/analyze.js";
import { analyzeIlan } from "../src/scan.js";
import {
  extractPdfUrls,
  stripBbcode,
  toRawIlan as kkToRaw,
  type KkAltIlan,
  type KkDetail,
  type KkListItem,
} from "../src/sources/kariyerkapisi.js";
import { findSonBasvuru, kurumAdiFromBaslik, parseCesitliIlanUrl, parseIlanListPage, toRawIlan as rgToRaw } from "../src/sources/resmigazete.js";
import { parseIskurResults, toRawIlan as iskurRaw } from "../src/sources/iskur.js";

const fx = (n: string) => readFileSync(new URL(`./fixtures/${n}`, import.meta.url));

describe("Kariyer Kapısı", () => {
  const list = JSON.parse(fx("kariyerkapisi_SearchIlanPublic_il0.json").toString("utf8")) as KkListItem[];
  const detail = JSON.parse(fx("kariyerkapisi_GetIlanPreviewPublic_POST.json").toString("utf8")) as KkDetail;

  it("liste + detay → RawIlan", () => {
    const r = kkToRaw(list[0], detail);
    expect(r.kaynakId).toBe(list[0].guid);
    expect(r.kaynakUrl).toBe(`https://kariyerkapisi.gov.tr/IlanDetay?i=${list[0].guid}`);
    expect(r.kurumAdi).toMatch(/SOSYAL GÜVENLİK/);
    expect(r.metin).not.toMatch(/\[b\]|\[\/b\]/);
    // 2026-11-22 23:59 İstanbul = 20:59 UTC
    expect(r.sonBasvuruTarihi?.toISOString()).toBe("2026-11-22T20:59:00.000Z");
  });
  it("alt ilan: SGK -> Türkiye geneli, KPSS puan türleri alt ilan metninden", () => {
    const alt = JSON.parse(fx("kariyerkapisi_altilan_sgk.json").toString("utf8")) as KkAltIlan[];
    const r = kkToRaw(list[0], detail, "", false, alt);
    expect(r.illerHint).toEqual(["TÜRKİYE GENELİ"]);
    expect(r.metin).toContain("SOSYAL GÜVENLİK DENETMEN YARDIMCISI");
    const a = analyzeIlan(r);
    expect(a.qualifies).toBe(true);
    expect(a.ilKodlari).toEqual(["genel"]);
    expect(a.iller).toEqual([]);
    expect(a.puanTurleri).toEqual(["P39", "P40", "P41", "P42", "P43", "P48"]);
  });
  it("alt ilan yoksa ipucusuz işlenir", () => {
    expect(kkToRaw(list[0], detail).illerHint).toEqual([]);
  });
  it("BBCode temizleme ve PDF bağlantıları", () => {
    expect(stripBbcode("[b]Merhaba[/b] [url=https://a.com/x.pdf]Tablo[/url]")).toContain("https://a.com/x.pdf");
    expect(extractPdfUrls("bkz https://a.com/x.pdf ve https://b.com/y.PDF")).toHaveLength(2);
  });
  it("sentetik Balıkesir P94 ilanı eşleşir", () => {
    const item = { ...list[0], ilanBaslik: "X Bakanlığı - Sürekli İşçi" };
    const r = kkToRaw(item, { ilanMetni: "[b]BALIKESİR[/b] ilinde KPSS P94 puan türüyle 3 personel alınacaktır." });
    expect(analyze(r)).toMatchObject({ qualifies: true, ilKodlari: ["balikesir"], puanTurleri: ["P94"] });
  });
});

describe("Resmî Gazete", () => {
  const html = new TextDecoder("windows-1254").decode(fx("resmigazete_ilan_cesitli_2025-12-31.htm"));
  const url = "https://www.resmigazete.gov.tr/ilanlar/eskiilanlar/2025/12/20251231-4.htm";
  const entries = parseIlanListPage(html, url);

  it("PDF bağlantılarını ve başlıkları çıkarır", () => {
    expect(entries.length).toBeGreaterThan(100);
    const bal = entries.find((e) => /Balıkesir Üniversitesi/.test(e.baslik));
    expect(bal?.pdfUrl).toBe("https://www.resmigazete.gov.tr/ilanlar/eskiilanlar/2025/12/20251231-4-42.pdf");
    expect(bal?.n).toBe(42);
  });
  it("indeksten Çeşitli İlanlar bağlantısı", () => {
    const idx = new TextDecoder("windows-1254").decode(fx("resmigazete_index_2026-11-21.htm"));
    expect(parseCesitliIlanUrl(idx)).toBe("https://www.resmigazete.gov.tr/ilanlar/eskiilanlar/2026/11/20261121-4.htm");
    expect(parseCesitliIlanUrl("<html></html>")).toBeNull();
  });
  it("kurum adı normalleştirme", () => {
    expect(kurumAdiFromBaslik("Balıkesir Üniversitesi Rektörlüğünden:")).toBe("Balıkesir Üniversitesi Rektörlüğü");
    expect(kurumAdiFromBaslik("Milli Eğitim Bakanlığından:")).toBe("Milli Eğitim Bakanlığı");
  });
  it("son başvuru tarihi", () => {
    const d = findSonBasvuru("Başvurular için son başvuru tarihi 16/02/2026 olup");
    expect(d?.toISOString()).toBe("2026-02-16T20:59:59.000Z");
    expect(findSonBasvuru("tarih yok")).toBeNull();
  });
  it("sentetik PDF metni Balıkesir P94 eşleşir", () => {
    const e = { n: 7, pdfUrl: "https://x/y.pdf", baslik: "Bandırma Üniversitesi Rektörlüğünden:" };
    const r = rgToRaw(e, "20261121", [2026, 11, 21], "SÖZLEŞMELİ PERSONEL ALIM İLANI\nBalikesir KPSS P94 ile");
    expect(r.kaynakId).toBe("20261121-4-7");
    expect(r.pozisyon).toMatch(/İLANI/);
    expect(analyze(r)).toMatchObject({ qualifies: true, ilKodlari: ["balikesir"], puanTurleri: ["P94"] });
  });
});

describe("İŞKUR", () => {
  it("sonuç tablosu ayrıştırılır", () => {
    const rows = parseIskurResults(fx("iskur_results_kamu_tumiller.html").toString("utf8"));
    expect(rows.length).toBe(2);
    expect(rows[0]).toMatchObject({ no: "00009908955", meslek: "Beden İşçisi (Genel)", sonBasvuru: "24.11.2026" });
    expect(rows[0].isveren).toMatch(/KARAYOLLARI|KARAYOLLAR/);
    expect(rows[0].tur).toBe("Kamu / Daimi / Tam Zamanlı");
  });
  it("kayıt yoksa boş döner", () => {
    expect(parseIskurResults(fx("iskur_results_balikesir_kamu.html").toString("utf8"))).toEqual([]);
  });
  it("zorla=false eşleşmez; zorla=true (ISKUR_ETKIN) Balıkesir ilanı qualifies", () => {
    const row = parseIskurResults(fx("iskur_results_kamu_tumiller.html").toString("utf8"))[0];
    const n = iskurRaw(row, false);
    expect(analyzeIlan(n).qualifies).toBe(false);
    expect(n.illerHint).toEqual(["BALIKESİR"]);
    const z = iskurRaw(row, true);
    expect(z.eslesmeyiZorla).toBe(true);
    expect(analyzeIlan(z)).toMatchObject({ qualifies: true, ilKodlari: ["balikesir"] });
    expect(z.metin).toMatch(/doğrulanamıyor/);
    expect(z.kaynakUrl).toContain("uiID=00009908955");
    expect(z.sonBasvuruTarihi?.toISOString()).toBe("2026-11-24T20:59:59.000Z");
  });
});
