import { initializeApp } from "firebase-admin/app";
import { getFirestore, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { sendIlanBildirimi } from "./notify.js";
import { runScan } from "./scan.js";
import { sources } from "./sources/index.js";

initializeApp();
getFirestore().settings({ ignoreUndefinedProperties: true });
const REGION = "europe-west1";

/** Cloud Scheduler: 5 saatte bir kaynakları tarar. */
export const taraIlanlar = onSchedule(
  { schedule: "every 5 hours", timeZone: "Europe/Istanbul", region: REGION, timeoutSeconds: 540, memory: "512MiB" },
  async () => {
    const db = getFirestore();
    const reports = await runScan(db, sources);
    await db.collection("tarama_loglari").add({ calistiAt: Timestamp.now(), reports });
  },
);

/** Yeni ilan eklendiği anda tetiklenir; yalnızca gerçekten yeni dokümanlarda çalışır. */
export const yeniIlanBildirimi = onDocumentCreated({ document: "ilanlar/{id}", region: REGION, retry: true }, async (event) => {
  const d = event.data?.data();
  if (!d) return;
  try {
    await sendIlanBildirimi(getFirestore(), event.params.id, d);
  } catch (e) {
    logger.error("Bildirim gönderilemedi", { id: event.params.id, error: String(e) });
    throw e;
  }
});
