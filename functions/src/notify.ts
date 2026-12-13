import { Timestamp, type Firestore } from "firebase-admin/firestore";
import { getMessaging, type Message } from "firebase-admin/messaging";
import { logger } from "firebase-functions";

export interface IlanDoc {
  kurumAdi?: unknown;
  pozisyon?: unknown;
  il?: unknown;
  ilKodlari?: unknown;
  puanTurleri?: unknown;
}

/** FCM koşulunda en fazla 5 topic: 1 il + 4 puan türü. */
const PT_GRUP = 4;

const strList = (v: unknown): string[] => (Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : []);

/**
 * Saf fonksiyon: her il için, puan türleri 4'lü gruplara bölünmüş koşullu mesajlar üretir.
 * Koşul: `'il_x' in topics && ('pt_a' in topics || 'pt_b' in topics ...)`.
 */
export function buildMessages(id: string, d: IlanDoc): Message[] {
  const title = String(d.kurumAdi ?? "Yeni ilan");
  const iller = [...new Set(strList(d.ilKodlari))];
  const pts = [...new Set(strList(d.puanTurleri).map((p) => `pt_${p.toLowerCase()}`))];
  const body = `${String(d.pozisyon ?? "")} · ${String(d.il ?? "")} · KPSS ${strList(d.puanTurleri).join(", ")}`.trim();

  const msgs: Message[] = [];
  for (const il of iller) {
    for (let i = 0; i < pts.length; i += PT_GRUP) {
      const ptKosul = pts
        .slice(i, i + PT_GRUP)
        .map((t) => `'${t}' in topics`)
        .join(" || ");
      msgs.push({
        condition: `'il_${il}' in topics && (${ptKosul})`,
        notification: { title, body },
        data: { ilanId: id, title, body },
        android: { priority: "high", notification: { channelId: "yeni_ilanlar", tag: id } },
      });
    }
  }
  return msgs;
}

/**
 * Aynı ilan için ikinci bildirim gitmesin: `bildirimler/{id}` kilidi. Gönderildiyse true.
 * Tüm gönderimler başarılıysa kilit yazılır; biri başarısızsa hata fırlatılır (yeniden deneme `tag` sayesinde
 * cihazda aynı bildirimin yerini alır).
 */
export async function sendIlanBildirimi(db: Firestore, id: string, d: IlanDoc): Promise<boolean> {
  const lock = db.collection("bildirimler").doc(id);
  if ((await lock.get()).exists) return false;
  const msgs = buildMessages(id, d);
  if (msgs.length === 0) {
    // Eski biçimli ilan (il/puan türü alanı yok): gönderilecek koşul üretilemez; döngüye girmesin.
    logger.warn("Bildirim atlandı: ilKodlari/puanTurleri yok", { id });
    await lock.set({ gonderildiAt: Timestamp.now(), atlandi: true });
    return false;
  }
  const results = await Promise.allSettled(msgs.map((m) => getMessaging().send(m)));
  const failed = results.filter((r): r is PromiseRejectedResult => r.status === "rejected");
  if (failed.length > 0) {
    throw new Error(`${failed.length}/${msgs.length} bildirim gönderilemedi: ${String(failed[0].reason)}`);
  }
  await lock.set({ gonderildiAt: Timestamp.now() });
  logger.info("Bildirim gönderildi", { id, gonderim: msgs.length });
  return true;
}

/** Son 3 günde eklenmiş ama bildirimi gitmemiş ilanları gönderir (Functions tetikleyicisi olmayan kurulum için). */
export async function bekleyenBildirimleriGonder(db: Firestore): Promise<number> {
  const since = Timestamp.fromMillis(Date.now() - 3 * 86400_000);
  const snap = await db.collection("ilanlar").where("createdAt", ">", since).get();
  let sent = 0;
  for (const doc of snap.docs) {
    try {
      if (await sendIlanBildirimi(db, doc.id, doc.data())) sent++;
    } catch (e) {
      logger.error("Bildirim gönderilemedi (sonraki turda yeniden denenecek)", { id: doc.id, error: String(e) });
    }
  }
  return sent;
}
