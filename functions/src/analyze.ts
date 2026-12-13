import { normalize } from "./filter.js";
import iller from "./data/iller.json";

export interface AnalyzeInput {
  metin: string;
  kurumAdi?: string;
  pozisyon?: string;
  /** Kaynağın yapısal il adları (örn. Kariyer Kapısı kontenjanList[].il). */
  illerHint?: string[];
}

export interface AnalyzeResult {
  qualifies: boolean;
  iller: string[];
  ilKodlari: string[];
  puanTurleri: string[];
}

interface Il {
  ad: string;
  slug: string;
  aliases: string[];
}

const ILLER: Il[] = iller;
const MAX_IL = 10;
const PENCERE = 200;

// Sözleşme: contract/KONTRAT.md
const RE_KPSS_PT = /kpss\s*[-–]?\s*p\s*-?\s*(\d{1,3})(?!\d)/g;
const RE_PT = /(?<![a-z0-9])p\s*-?\s*(\d{1,3})(?!\d)/g;
const RE_PT_PUAN = /(?<![a-z0-9])p\s*-?\s*(\d{1,3})(?!\d)\s*puan/g;

const escapeRe = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
const boundary = (x: string) => new RegExp(`(?<![a-z0-9])${escapeRe(x)}(?![a-z0-9])`);

const ilRegexler = ILLER.map((il) => ({
  il,
  re: [il.slug, ...il.aliases.map(normalize)].map(boundary),
}));

function puanTurleriBul(n: string, kpssIdx: number[], rule3: RegExpMatchArray[]): string[] {
  const nums = new Set<number>();
  for (const m of n.matchAll(RE_KPSS_PT)) nums.add(Number(m[1]));
  for (const i of kpssIdx) {
    for (const m of n.slice(i + 4, i + 4 + PENCERE).matchAll(RE_PT)) nums.add(Number(m[1]));
  }
  for (const m of rule3) nums.add(Number(m[1]));
  return [...nums].sort((a, b) => a - b).map((x) => `P${x}`);
}

function ilBul(n: string, hint: string[] | undefined): Il[] {
  const hints = [...new Set((hint ?? []).map((h) => normalize(h).trim()).filter(Boolean))];
  if (hints.length > 0) {
    // "turkiye geneli" / "bakanlik merkez teskilati" / "yurt disi teskilati" hiçbir slug ile eşleşmez: il sayılmaz.
    return ILLER.filter((il) => hints.includes(il.slug));
  }
  return ilRegexler.filter(({ re }) => re.some((r) => r.test(n))).map((x) => x.il);
}

export function analyze(input: AnalyzeInput): AnalyzeResult {
  const n = normalize(`${input.kurumAdi ?? ""} ${input.pozisyon ?? ""} ${input.metin}`);

  const kpssIdx: number[] = [];
  for (let i = n.indexOf("kpss"); i >= 0; i = n.indexOf("kpss", i + 1)) kpssIdx.push(i);
  const rule3 = [...n.matchAll(RE_PT_PUAN)];
  const qualifies = kpssIdx.length > 0 || rule3.length > 0;

  const pts = puanTurleriBul(n, kpssIdx, rule3);
  const bulunan = ilBul(n, input.illerHint).sort((a, b) => (a.slug < b.slug ? -1 : a.slug > b.slug ? 1 : 0));
  const genel = bulunan.length === 0 || bulunan.length > MAX_IL;

  return {
    qualifies,
    iller: genel ? [] : bulunan.map((i) => i.ad),
    ilKodlari: genel ? ["genel"] : bulunan.map((i) => i.slug),
    puanTurleri: pts.length ? pts : ["belirsiz"],
  };
}
