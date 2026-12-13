import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { analyze } from "../src/analyze.js";

const read = (rel: string) => readFileSync(new URL(rel, import.meta.url), "utf8");

interface Vaka {
  name: string;
  metin: string;
  illerHint?: string[];
  beklenen: { qualifies: boolean; ilKodlari: string[]; iller: string[]; puanTurleri: string[] };
}

const { cases } = JSON.parse(read("../../contract/vectors.json")) as { cases: Vaka[] };

describe("analyze: sözleşme vektörleri", () => {
  it("vektör dosyası boş değil", () => expect(cases.length).toBeGreaterThan(0));
  for (const c of cases) {
    it(c.name, () => {
      expect(analyze({ metin: c.metin, illerHint: c.illerHint })).toEqual(c.beklenen);
    });
  }
});

describe("analyze: kurumAdi ve pozisyon da taranır", () => {
  it("il kurum adından, KPSS pozisyondan", () => {
    const a = analyze({ metin: "alım", kurumAdi: "Bandırma Üniversitesi, Balıkesir", pozisyon: "KPSS P94 ile" });
    expect(a).toEqual({ qualifies: true, ilKodlari: ["balikesir"], iller: ["Balıkesir"], puanTurleri: ["P94"] });
  });
});

describe("iller.json kopyaları", () => {
  it("sözleşme, functions ve android kopyaları birebir aynı", () => {
    const sozlesme = read("../../contract/iller.json");
    expect(JSON.parse(read("../src/data/iller.json"))).toEqual(JSON.parse(sozlesme));
    expect(read("../src/data/iller.json")).toBe(sozlesme);
    expect(read("../../android/app/src/main/assets/iller.json")).toBe(sozlesme);
    expect(JSON.parse(sozlesme)).toHaveLength(81);
  });
});
