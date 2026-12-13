import { describe, expect, it } from "vitest";
import { buildMessages } from "../src/notify.js";

const topics = (cond: string) => cond.match(/'[a-z0-9_]+' in topics/g)!.length;
type M = { condition: string };

describe("buildMessages", () => {
  const base = { kurumAdi: "SGK", pozisyon: "Denetmen", il: "2 il" };

  it("her il için ayrı gönderim; koşul biçimi", () => {
    const m = buildMessages("abc", { ...base, ilKodlari: ["ankara", "genel"], puanTurleri: ["P94", "belirsiz"] }) as M[];
    expect(m).toHaveLength(2);
    expect(m[0].condition).toBe("'il_ankara' in topics && ('pt_p94' in topics || 'pt_belirsiz' in topics)");
    expect(m[1].condition).toContain("'il_genel' in topics");
  });

  it("puan türleri 4'lü gruplara bölünür; koşulda en fazla 1 il + 4 PT", () => {
    const pts = Array.from({ length: 10 }, (_, i) => `P${39 + i}`);
    const m = buildMessages("abc", { ...base, ilKodlari: ["izmir", "kars"], puanTurleri: pts }) as M[];
    expect(m).toHaveLength(2 * 3); // 2 il x ceil(10/4)
    for (const x of m) expect(topics(x.condition)).toBeLessThanOrEqual(5);
    const izmir = m.filter((x) => x.condition.startsWith("'il_izmir'"));
    expect(izmir.map((x) => topics(x.condition) - 1)).toEqual([4, 4, 2]);
    const tum = izmir.flatMap((x) => x.condition.match(/pt_p\d+/g)!);
    expect(tum).toEqual(pts.map((p) => `pt_${p.toLowerCase()}`));
  });

  it("mesaj içeriği; topic kullanılmaz", () => {
    const [m] = buildMessages("id1", { ...base, il: "Ankara", ilKodlari: ["ankara"], puanTurleri: ["P12", "P13"] });
    expect(m).toMatchObject({
      notification: { title: "SGK", body: "Denetmen · Ankara · KPSS P12, P13" },
      data: { ilanId: "id1", title: "SGK", body: "Denetmen · Ankara · KPSS P12, P13" },
      android: { priority: "high", notification: { channelId: "yeni_ilanlar", tag: "id1" } },
    });
    expect(m).not.toHaveProperty("topic");
  });

  it("il/puan türü yoksa gönderim üretmez", () => {
    expect(buildMessages("x", base)).toEqual([]);
  });
});
