/** Verilen gün için Europe/Istanbul 23:59:59 (UTC+3) anı. */
export function istanbulEndOfDay(y: number, m: number, d: number): Date {
  return new Date(Date.UTC(y, m - 1, d, 20, 59, 59));
}

/** Istanbul gün başlangıcı (00:00 UTC+3). */
export function istanbulStartOfDay(y: number, m: number, d: number): Date {
  return new Date(Date.UTC(y, m - 1, d, -3, 0, 0));
}

/** "dd.MM.yyyy" veya "dd/MM/yyyy" → [y,m,d] */
export function parseTrDate(s: string): [number, number, number] | null {
  const m = /(\d{1,2})[./](\d{1,2})[./](\d{4})/.exec(s);
  if (!m) return null;
  const [y, mo, d] = [Number(m[3]), Number(m[2]), Number(m[1])];
  return y >= 2000 && y <= 2100 && mo >= 1 && mo <= 12 && d >= 1 && d <= 31 ? [y, mo, d] : null;
}
