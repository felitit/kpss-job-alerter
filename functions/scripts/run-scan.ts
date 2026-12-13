// Functions/Blaze olmadan çalıştırma: GitHub Actions (veya herhangi bir sunucu) bu betiği 5 saatte bir çalıştırır.
// Gerekli ortam değişkeni: FIREBASE_SERVICE_ACCOUNT (servis hesabı anahtarının JSON içeriği).
import { cert, initializeApp } from "firebase-admin/app";
import { getFirestore, Timestamp } from "firebase-admin/firestore";
import { bekleyenBildirimleriGonder } from "../src/notify.js";
import { runScan } from "../src/scan.js";
import { sources } from "../src/sources/index.js";

async function main() {
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
  if (!raw) throw new Error("FIREBASE_SERVICE_ACCOUNT tanımlı değil");
  initializeApp({ credential: cert(JSON.parse(raw)) });
  const db = getFirestore();
  db.settings({ ignoreUndefinedProperties: true });

  const reports = await runScan(db, sources);
  const sent = await bekleyenBildirimleriGonder(db);
  await db.collection("tarama_loglari").add({ calistiAt: Timestamp.now(), reports, bildirim: sent });
  console.table(reports);
  console.log(`Gönderilen bildirim: ${sent}`);
}

main().then(
  () => process.exit(0),
  (e) => {
    console.error(e);
    process.exit(1);
  },
);
