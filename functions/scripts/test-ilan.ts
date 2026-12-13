// Uçtan uca deneme: "TEST" etiketli bir ilan ekler ve bildirimi gönderir.
//   npx tsx scripts/test-ilan.ts                        -> Balıkesir / P94
//   npx tsx scripts/test-ilan.ts --il=izmir --pt=P3     -> İzmir / P3 (doc id: test-ilan-izmir-p3)
//   npx tsx scripts/test-ilan.ts --sil                  -> "test-ilan*" ilanlarını ve bildirim kilitlerini siler
import { cert, initializeApp } from "firebase-admin/app";
import { getFirestore, Timestamp, type Firestore } from "firebase-admin/firestore";
import { bekleyenBildirimleriGonder } from "../src/notify.js";
import ILLER from "../src/data/iller.json";

const arg = (name: string) => process.argv.find((a) => a.startsWith(`--${name}=`))?.slice(name.length + 3);

async function silTest(db: Firestore, kol: string) {
  const snap = await db.collection(kol).get();
  const docs = snap.docs.filter((d) => d.id.startsWith("test-ilan"));
  await Promise.all(docs.map((d) => d.ref.delete()));
  return docs.length;
}

async function main() {
  initializeApp({ credential: cert(JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT ?? "{}")) });
  const db = getFirestore();
  if (process.argv.includes("--sil")) {
    const n1 = await silTest(db, "ilanlar");
    const n2 = await silTest(db, "bildirimler");
    console.log(`Silindi: ${n1} test ilanı, ${n2} bildirim kilidi`);
    return;
  }
  const slug = (arg("il") ?? "balikesir").toLowerCase();
  const pt = (arg("pt") ?? "P94").toUpperCase();
  if (!/^P\d{1,3}$/.test(pt)) throw new Error(`Geçersiz --pt: ${pt} (örn. P94)`);
  const il = ILLER.find((x) => x.slug === slug);
  if (!il) throw new Error(`Bilinmeyen --il: ${slug} (slug, örn. balikesir)`);

  const now = Timestamp.now();
  await db.collection("ilanlar").doc(`test-ilan-${slug}-${pt.toLowerCase()}`).set({
    kurumAdi: "TEST — Örnek Kurum",
    pozisyon: "Sözleşmeli Personel (deneme ilanı)",
    ilanTarihi: now,
    sonBasvuruTarihi: Timestamp.fromMillis(Date.now() + 5 * 86400_000),
    ozetSartlar: `Bu bir deneme ilanıdır. ${il.ad}, KPSS ${pt}, ortaöğretim mezunu. Gerçek bir ilan değildir.`,
    kaynakUrl: "https://kariyerkapisi.gov.tr",
    kaynak: "kariyerkapisi",
    il: il.ad,
    iller: [il.ad],
    ilKodlari: [slug],
    puanTurleri: [pt],
    createdAt: now,
  });
  console.log("Gönderilen bildirim:", await bekleyenBildirimleriGonder(db));
}
main().then(() => process.exit(0), (e) => { console.error(e); process.exit(1); });
