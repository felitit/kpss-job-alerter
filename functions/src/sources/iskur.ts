import * as cheerio from "cheerio";
import { logger } from "firebase-functions";
import { istanbulEndOfDay, parseTrDate } from "../dates.js";
import { UA } from "../http.js";
import type { RawIlan, ScanContext, Source } from "../types.js";

const SEARCH_URL = "https://esube.iskur.gov.tr/Istihdam/AcikIsIlanAra.aspx";
const DETAIL_URL = (no: string) => `https://esube.iskur.gov.tr/Istihdam/AcikIsIlanDetay.aspx?uiID=${no}&isyeriTuru=Kamu`;
const BALIKESIR_ID = "10";
const GRID = "#ctl04_ctlGridAcikIslerListeDetail";

export interface IskurRow {
  no: string;
  meslek: string;
  isveren: string;
  tur: string; // "Kamu / Daimi / Tam Zamanlı"
  pozisyon: string;
  yer: string;
  sonBasvuru: string; // dd.MM.yyyy
}

const clean = (s: string) => s.replace(/\s+/g, " ").trim();

/** Arama sonucu tablosunu ayrıştırır (saf fonksiyon; "kayıt bulunamadı" → []). */
export function parseIskurResults(html: string): IskurRow[] {
  const $ = cheerio.load(html);
  const rows: IskurRow[] = [];
  $(`${GRID} > tbody > tr`).each((_, tr) => {
    const t = $(tr);
    const no = clean(t.find("[data-ilanno]").first().attr("data-ilanno") ?? "") || clean(t.find("td:last-child a").first().text());
    if (!/^\d{6,}$/.test(no)) return;
    const sp = (suffix: string) => clean(t.find(`[id$='${suffix}']`).first().text());
    rows.push({
      no,
      meslek: clean(t.find("td:first-child a").first().text()),
      isveren: sp("ctlIsverenDL"),
      tur: [sp("ctlIsverenTurDL"), sp("ctlCalismaPeriyotDL"), sp("ctlCalismaSekliDL")].filter(Boolean).join(" / "),
      pozisyon: sp("Label9"),
      yer: sp("ctlCalismaYeriDL"),
      sonBasvuru: sp("ctlSonBasvuruTarihi"),
    });
  });
  return rows;
}

/**
 * İlan detayları İŞKUR'da giriş gerektirdiğinden "KPSS P94" şartı doğrulanamaz.
 * `zorla` true ise (kaynak yalnızca ISKUR_ETKIN=1 iken taranır) Balıkesir'deki TÜM kamu ilanları,
 * "P94 doğrulanamıyor" notuyla qualifies sayılır.
 */
export function toRawIlan(r: IskurRow, zorla: boolean): RawIlan {
  const sb = parseTrDate(r.sonBasvuru);
  const not = "KPSS P94 şartı İŞKUR'da doğrulanamıyor (ilan detayı için giriş gerekir).";
  return {
    kaynak: "iskur",
    kaynakId: r.no,
    kaynakUrl: DETAIL_URL(r.no),
    kurumAdi: r.isveren,
    pozisyon: r.meslek,
    ilanTarihi: new Date(),
    sonBasvuruTarihi: sb ? istanbulEndOfDay(...sb) : null,
    metin: `${r.tur} · ${r.pozisyon} açık pozisyon · ${r.yer}${zorla ? ` · ${not}` : ""}`,
    il: "Balıkesir",
    illerHint: ["BALIKESİR"],
    eslesmeyiZorla: zorla,
  };
}

export const iskur: Source = {
  name: "iskur",
  async fetchIlanlar(ctx: ScanContext): Promise<RawIlan[]> {
    if (process.env.ISKUR_ETKIN !== "1") {
      logger.info("İŞKUR kaynağı kapalı (etkinleştirmek için ISKUR_ETKIN=1)");
      return [];
    }
    let chromium: typeof import("playwright").chromium;
    try {
      ({ chromium } = await import("playwright"));
    } catch {
      throw new Error("İŞKUR: playwright yüklü değil (tarayıcı otomasyonu gerekir); kaynak atlandı");
    }
    const browser = await chromium.launch({ headless: true });
    try {
      const page = await (
        await browser.newContext({ locale: "tr-TR", timezoneId: "Europe/Istanbul", userAgent: UA })
      ).newPage();
      await page.goto(SEARCH_URL, { waitUntil: "domcontentloaded", timeout: 45000 });
      if (/Request Rejected/i.test(await page.content())) throw new Error("İŞKUR WAF engeli (tarayıcıyla da reddedildi)");

      await page.check("input[name='ctl04$IsyeriTuruRadios'][value='kamuRadio']");
      await page.waitForTimeout(1500);
      await page.selectOption("select[name='ctl04$ctlIl']", BALIKESIR_ID);
      await page.waitForTimeout(1500);
      await page.locator("[href*='CommandItem_Search']").first().click({ timeout: 15000 });
      await page.waitForLoadState("networkidle", { timeout: 45000 }).catch(() => undefined);
      await page.waitForTimeout(2500);

      const html = await page.content();
      if (/Request Rejected/i.test(html)) throw new Error("İŞKUR WAF engeli (arama reddedildi)");
      if (!html.includes("ctlGridAcikIslerListeDetail")) throw new Error("İŞKUR sonuç tablosu bulunamadı (sayfa yapısı değişmiş olabilir)");

      const rows = parseIskurResults(html);
      logger.info("İŞKUR Balıkesir kamu ilanları", { adet: rows.length });
      const fresh = await ctx.unknown("iskur", rows.map((r) => r.no));
      return rows.filter((r) => fresh.has(r.no)).map((r) => toRawIlan(r, true));
    } finally {
      await browser.close();
    }
  },
};
