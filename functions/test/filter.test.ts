import { describe, expect, it } from "vitest";
import { normalize } from "../src/filter.js";
import { ilanId } from "../src/hash.js";
import { ilEtiketi, ozetle } from "../src/scan.js";

describe("filter", () => {
  it("normalize İ", () => expect(normalize("İSTANBUL ŞÖĞÜÇ")).toBe("istanbul soguc"));
  it("normalize ı, â/î/û ve boşluk daraltma", () => expect(normalize("Iğdır  âîû\n x")).toBe("igdir aiu x"));
});

describe("hash", () => {
  it("kararlı ve kaynağa bağlı", () => {
    expect(ilanId("iskur", "42")).toBe(ilanId("iskur", " 42 "));
    expect(ilanId("iskur", "42")).not.toBe(ilanId("resmigazete", "42"));
  });
});

describe("ozetle", () => {
  it("uzun metni keser", () => expect(ozetle("a ".repeat(500)).length).toBeLessThanOrEqual(402));
  it("kpss çevresini seçer", () => {
    const t = "x ".repeat(500) + "Balıkesir KPSS P94 şartı" + " y".repeat(500);
    expect(ozetle(t)).toContain("KPSS P94");
  });
  it("kpss yoksa P-kodu çevresini seçer", () => {
    const t = "x ".repeat(500) + "P94 puan türü" + " y".repeat(500);
    expect(ozetle(t)).toContain("P94");
  });
  it("hiçbiri yoksa ilk 400 karakter", () => {
    const t = "abc ".repeat(300);
    expect(ozetle(t)).toBe(`${t.trim().slice(0, 400).trim()}…`);
  });
});

describe("ilEtiketi", () => {
  it("tek il, genel ve çoklu il", () => {
    expect(ilEtiketi({ ilKodlari: ["balikesir"], iller: ["Balıkesir"] })).toBe("Balıkesir");
    expect(ilEtiketi({ ilKodlari: ["genel"], iller: [] })).toBe("Türkiye geneli");
    expect(ilEtiketi({ ilKodlari: ["kars", "van"], iller: ["Kars", "Van"] })).toBe("2 il");
  });
});
