export type Kaynak = "kariyerkapisi" | "iskur" | "resmigazete";

/** Bir kaynaktan çekilen ham ilan (filtre öncesi). */
export interface RawIlan {
  kaynak: Kaynak;
  /** Kaynağın kendi kararlı kimliği (mükerrer kontrolü için; URL biçimine bağlı değil). */
  kaynakId: string;
  kaynakUrl: string;
  kurumAdi: string;
  pozisyon: string;
  ilanTarihi: Date;
  sonBasvuruTarihi: Date | null;
  /** Filtrelemek ve özet çıkarmak için ilanın tüm metni. */
  metin: string;
  /** Kaynağın kendi il bilgisi varsa (örn. "Balıkesir"). Bilgi amaçlı; sınıflandırma `illerHint` ile yapılır. */
  il?: string;
  /** Kaynağın yapısal il adları (örn. Kariyer Kapısı kontenjanList[].il); analyze'a ipucu olarak verilir. */
  illerHint?: string[];
  /** Ek belge (PDF) okunamadı: eşleşmezse "tarandı" işaretlenmez, sonraki turda yeniden denenir. */
  eksik?: boolean;
  /** true ise analyze sonucundan bağımsız qualifies sayılır (metin doğrulaması yapılamayan kaynak, örn. İŞKUR). */
  eslesmeyiZorla?: boolean;
}

export interface ScanContext {
  /** Verilen kimliklerden henüz taranmamış olanları döndürür (toplu okuma). */
  unknown(kaynak: Kaynak, kaynakIds: string[]): Promise<Set<string>>;
  /** Bu zamandan (ms epoch) sonra yeni iş başlatma; eldeki kısmi sonuçla dön. */
  deadline: number;
}

export interface Source {
  name: Kaynak;
  fetchIlanlar(ctx: ScanContext): Promise<RawIlan[]>;
}

export interface SourceReport {
  kaynak: Kaynak;
  ok: boolean;
  fetched: number;
  matched: number;
  created: number;
  error?: string;
}
