# Ortak sözleşme (TypeScript ↔ Kotlin)

Tek doğruluk kaynağı. TS (`functions/`) ve Kotlin (`android/`) aynı davranışı üretmeli; ortak test vektörleri `vectors.json` içinde.

## Dosyalar
- `iller.json`: 81 il `{ad, slug, aliases[]}`. Kopyalar: `functions/src/data/iller.json`, `android/app/src/main/assets/iller.json` (vitest, üçünün aynı olduğunu doğrular).
- `vectors.json`: ortak test vektörleri. TS: `functions/test/analyze.test.ts`; Kotlin: `AnalyzeTest` (JVM birim testi, dosya yolu `../../contract/vectors.json`).

## normalize(s)
`s.lowercase(tr-TR)`, sonra: ı→i ş→s ğ→g ü→u ö→o ç→c â→a î→i û→u; ardışık boşlukları tek boşluk yap. (Apostrof ve noktalama KALIR.)

## analyze({metin, kurumAdi?, pozisyon?, illerHint?})
`N = normalize(kurumAdi + " " + pozisyon + " " + metin)`.

**Sınır (boundary):** `(?<![a-z0-9])X(?![a-z0-9])` (X: ifade). Kotlin'de aynı lookbehind/lookahead.

### puanTurleri
Üç kaynak, hepsinin birleşimi:
1. Her `kpss` geçişinin hemen sonrasında `kpss\s*[-–]?\s*p\s*-?\s*(\d{1,3})(?!\d)`
2. Her `kpss` geçişinden SONRAKİ 200 karakterlik pencerede `(?<![a-z0-9])p\s*-?\s*(\d{1,3})(?!\d)` (tüm eşleşmeler; ör. "KPSS P12, P13, P14")
3. Tüm metinde `(?<![a-z0-9])p\s*-?\s*(\d{1,3})(?!\d)\s*puan` (KPSS yazmadan "P94 puan türü")

Sonuç: `"P"+sayı`, tekrarsız, sayıya göre artan. Boşsa `["belirsiz"]`.

### qualifies
`N` içinde `kpss` geçiyor VEYA kural 3 eşleşti.

### iller / ilKodlari
- `illerHint` (kaynağın yapısal il adları, ör. KK `kontenjanList[].il`) varsa her biri normalize edilip `slug` ile eşleştirilir. `turkiye geneli`, `bakanlik merkez teskilati`, `yurt disi teskilati` sahte girdilerdir: yalnızca hiç il eşleşmezse `genel` sayılır.
- Hint boşsa metinde sınırla eşleşen `slug` ve `aliases` taranır.
- Sonuç il sayısı 0 ise veya 10'dan fazlaysa → `ilKodlari = ["genel"]`, `iller = []`.
- Aksi halde `ilKodlari` slug'a göre artan, `iller` aynı sırada görüntü adları.

## Firestore: `ilanlar/{id}`
`id = sha256(kaynak + "|" + kaynakId)` hex ilk 40 karakter. Alanlar: `kurumAdi, pozisyon, ilanTarihi(ts), sonBasvuruTarihi(ts|null), ozetSartlar, kaynakUrl, kaynak, il(string, görüntü: tek il adı | "Türkiye geneli" | "N il"), iller[], ilKodlari[], puanTurleri[], createdAt(ts)`.
Kaynak değerleri: `kariyerkapisi | resmigazete | iskur`.
Kısıtlar (kurallar): `iller ≤ 81`, `ilKodlari ≤ 81`, `puanTurleri ≤ 30`.

## FCM
- Abonelik topic'leri (uygulama): `il_<slug>` (`il_genel` dahil), `pt_<kod küçük harf>` (`pt_p94`, `pt_belirsiz`).
- Eski `ilanlar` topic'i KULLANILMAZ (uygulama abonelikten çıkar, sunucu göndermez).
- Sunucu, her il için bir koşul gönderir: `'il_x' in topics && ('pt_a' in topics || 'pt_b' in topics …)`; koşul başına en fazla 5 topic → PT'ler 4'lü gruplara bölünür.
- Mesaj: `notification{title,body}`, `data{ilanId,title,body}`, `android{priority:high, notification{channelId:"yeni_ilanlar", tag: ilanId}}` (çoklu il için cihazda tek bildirim).

## Varsayılan tercihler (uygulama)
`il = [balikesir]`, `pt = [p94]`, Türkiye geneli kapalı, PT belirsiz kapalı.
