# Web arayüzü planı

Web arayüzünün hangi sırayla yazılacağını ve nerede kaldığımızı gösterir. İşe başlamadan önce okunur; bir satır bitince durumu burada güncellenir.

- **Hedef:** Mobildeki 24 ekranın yaptığı işler web'de de yapılır.
- **Sıra:** Önce ana akış, sonra testler, en son kalan ekranlar. Süre yetmezse yalnız 3. aşamadaki sayfalar eksik kalır.
- **Durum:** "Bekliyor" → "Yapılıyor" → "Bitti". Bir satır, [bitti sayılma şartları](#bitti-sayılma-şartları) sağlanınca "Bitti" olur.
- Numaralar [docs/05](../SahaBul/docs/05-ui-ux-guidelines.md)'teki ekran numaralarıdır. Yazılar, renkler, akışlar ve hata mesajları oradan okunur, buraya kopyalanmaz. Yalnız sayfa düzeni web'e göre tasarlanır.

## Teknik yapı

Mobil uygulamayla aynı backend'i ve aynı `/api` adreslerini kullanır.

| Konu | Karar | Neden |
|---|---|---|
| Araçlar | React, TypeScript, Vite, React Router | Kurulumu kısa; yanlış yazılan API alanı derlemede yakalanır |
| Klasör | `web/`, `backend/` ile yan yana | İki proje birbirinden ayrı durur; kökteki `Dockerfile` ikisini tek imajda birleştirir |
| Yayın | Derlenen sayfaları Spring Boot sunar, adres aynı kalır | İkinci bir yayın ve CORS ayarı gerekmez; Selenium da tek uygulama açar |
| Selenium | Testin kullandığı öğelere `data-testid` verilir | Yazı veya görünüm değişince test bozulmaz |

### Yeni sayfa ekleme

Klasörler `web/src/` içindedir:

| Klasör | İçinde |
|---|---|
| `pages/` | Sayfalar. Yeni sayfa `App.tsx`'teki `contents` listesine adresiyle eklenir |
| `routing/` | Adresler, hangi sayfanın hangi role açık olduğu, menüler; sekmeye dönünce yenileme (`useOnReturn`), geri dönünce kaldığı yeri açma (`useRememberedScroll`), geri düğmesi (`useGoBack`) |
| `api/` | `api.get`, `api.post` gibi istekler, hata türleri, sayfa verisini yükleyen `useLoad`, ekrandaki veriyi arka planda yenileyebilen `useLiveLoad`, 20'şer yüklenen liste için `usePagedList` |
| `session/` | Oturum: `useSession()` açık olan kişiyi, giriş ve çıkışı verir; rol adları (`roleTexts`); giriş yapılana kadar bellekte bekleyen davet kodu (`pendingInvitation`) |
| `forms/` | Alan kuralları (`fieldRules`, kart için `cardRules`, işletme için `businessRules`, saha için `pitchRules`), formu gönderip hataları alanlara yazan `useForm`, geri sayım (`useCountdown`) |
| `components/` | Ortak parçalar: düğme, form alanları (`fields.tsx`), iskelet, hata ve boş görünümü (açılamayan saha için `PitchErrorView`), şerit, sekmeler, pencere (`Dialog`), onay penceresi (`ConfirmDialog`), gerekçe penceresi (`ReasonDialog`), arama alanı (`SearchField`, `useSearchText`), menü rozetleri (`MenuBadgeProvider`: okunmamış bildirim, bekleyen başvuru ve şikâyet), kart listesi (`PagedList`), filtre paneli ve etiketleri (`filters.tsx`), saha kartı, fotoğraflar (`PhotoView`), yorum kartı (`ReviewCard`), şikâyet bayrağı ve penceresi (`ComplaintFlag`, `ComplainDialog`), alıntı kutusu (`QuoteBox`), yıldız seçici (`StarPicker`), alt alta seçenekler (`OptionRows`), rezervasyon kartı (`BookingCard`), gün kutuları (`DayPicker`), geri düğmeli başlık (`PageHeader`), etiket ve değerler (`InfoCard`), kişi satırı ve baş harfler (`PersonRow`), satırlar ve açma kapama düğmesi (`RowCard`), durum etiketi (`Tag`, saha için `PitchStatusTag`), aylık takvim, gün veya aralık seçimi (`MonthCalendar`), işlemi engelleyen kayıtlar (`RecordRow`, rezervasyonlar için `ConflictDialog`), kaydedilmemiş değişiklik sorusu (`LeaveGuard`) |
| `format/` | Tarih, saat, para ve puanın yazılışı; tutar okuma; seçilebilen gün ve saatler; haftalık çalışma saatleri (`weekText`) |
| `styles/` | Renkler (`theme.css`), tema seçimi (`theme.ts`) ve temel yazı ayarları |

- Renk `theme.css`'teki değişkenden alınır, sayfaya renk kodu yazılmaz. Kişi temayı Hesabım'da seçer; seçmediyse cihazın temasına uyar. Seçim `styles/theme.ts` ile o tarayıcıda saklanır, renkleri `theme.css`'teki `data-theme` kuralları değiştirir.
- Giriş gerektiren sayfaya `withReturnTo(paths.login, adres)` ile gidilir; girişten sonra o adres açılır. Giriş, sayfadaki bir pencereden açılıyorsa bağlantıya `state={{ goBack: true }}` de verilir; aynı sayfa geçmişe ikinci kez eklenmez.
- Alanların `data-testid` adları `field-<alan>`, hatalarınki `error-<alan>`, formun düğmesininki `submit` olur.
- Kaydedilmemiş değişikliği olan formda çıkmadan önce `LeaveGuard` sorar. Başka nedenle sorulmadan çıkılmaması gereken sayfa `useBlocker` ile durdurulur; örneği Ödeme'dedir.
- Listesi ve ayrıntısı geniş ekranda yan yana duran sayfanın örneği Rezervasyonlarım'dır; iki adres aynı sayfayı açar.
- Veriyi değiştiren işlemden sonra pencere, `useLiveLoad`'un `afterChange`'i beklenerek kapatılır; ekranda eski veri kalmaz. Örneği Takvim'dedir.
- Arama, filtre ve sekme gibi seçimler sayfanın adresinde tutulur; yenileyince ve geri dönünce kaybolmaz.
- Dış siteden kod, stil veya yazı tipi yüklenmez; sayfanın güvenlik başlığı engeller.

### Bilgisayarda çalıştırma

1. `backend/` içinde backend'i başlatın: `./mvnw spring-boot:run`
2. `web/` içinde bir kez `npm ci`, sonra `npm run dev`. Sayfalar `http://localhost:5173` adresinde açılır, kod değişince yenilenir.

`npm run build` tür hatalarına bakar ve sayfaları `dist/` klasörüne derler. Yayında bu işi Docker yapar.

## 1. aşama: ana akış

| No | İş | Ekran | Rol | Durum |
|---|---|---|---|---|
| 1.1 | İskelet: React projesi, renkler, üst menü, API istemcisi, oturum ve çıkış, yükleniyor, hata ve boş durumları; sayfaların Spring Boot'tan açılması, Docker ve pipeline'da derlenmesi | — | — | Bitti |
| 1.2 | Giriş ve kayıt | 1, 2 | Hepsi | Bitti |
| 1.3 | Saha arama ve filtreler | 7 | Girişsiz, oyuncu | Bitti |
| 1.4 | Saha sayfası ve saat seçimi | 8 | Girişsiz, oyuncu | Bitti |
| 1.5 | Ödeme ve geri sayım | 10 | Oyuncu | Bitti |
| 1.6 | Rezervasyonlarım: solda liste, sağda ayrıntı ve iptal | 11, 12 | Oyuncu | Bitti |
| 1.7 | Takvim: saat kapatma ve açma, telefon rezervasyonu; takvimden açılan rezervasyon ayrıntısı ve gerekçeyle iptal | 17, 12 | Sahip, çalışan, yönetici | Bitti |
| 1.8 | İşletme başvuruları: onay ve ret, menüde bekleyen başvuru sayısı | 22 | Yönetici | Bitti |

## 2. aşama: testler

| No | İş | Durum |
|---|---|---|
| 2.1 | Selenium altyapısı: `e2e/` klasörü, test verisi, sahte e-posta, hata anında ekran görüntüsü | Bitti |
| 2.2 | Selenium senaryoları: kayıt ve giriş; saha bulup ödeme; rezervasyon iptali; saat kapatma ve telefon rezervasyonu; başvuru onayı ve reddi; yetkisiz sayfanın açılmaması | Bitti |
| 2.3 | Pipeline'a "E2E testleri" aşaması: integration ile deploy arasına | Bitti |
| 2.4 | AI Agent testi: eksik testleri bulur, yazar, çalıştırır ve raporlar; JaCoCo ölçümü ona ipucu verir. Kararlar [aşağıdadır](#ai-agent-testi) | Bitti |
| 2.5 | Pipeline'a "AI Agent testi" aşaması: E2E ile deploy arasına; geçen testler ve rapor pull request olarak açılır | Bitti |
| 2.6 | Pipeline denemesi: test düşünce yayının durduğu görülür. Kanıtı [25 numaralı çalışma](https://github.com/eneshasanbese/SahaBul-Web/actions/runs/53106803535): integration testi düştü; E2E, AI Agent ve Deploy çalışmadı | Bitti |

2.5 bitince YDG'nin istediği zincir tamamlanır: commit → build → unit → integration → E2E → AI Agent → deploy.

### AI Agent testi

Ajan, testi olmayan kuralları bulur ve testlerini yazar. Yapay zekâ servisi Google Gemini'dir: ana model 3.5 Flash-Lite, yedek model 3.1 Flash-Lite. İkisi de `GEMINI_API_KEY` değerindeki aynı anahtarı kullanır. Programı `ai-agent/`, prompt'ları `backend/src/test/resources/agent/` klasöründedir.

**Akış**

1. E2E testleri geçince başlar. Kaynak kodu, gereksinimleri, mevcut testleri ve JaCoCo'nun çalışmayan satırlar listesini okur.
2. Eksik testleri backend ve web için iki ayrı istekte arar, iki listeden sırayla seçer.
3. Seçtiği davranışı zaten sınayan bir test var mı diye benzer testlerin koduna baktırır; kendi önceki testleri de buna girer. Varsa o testi yazmaz, rapora "Zaten sınanıyor" diye yazar ve sıradaki eksiğe geçer.
4. Testi yazar, derleyip çalıştırır. Test, kural bozulsaydı düşecek veriyle hazırlanır; örneğin fiyat filtresi fiyatı farklı iki sahayla sınanır.
5. Test kendi hatası yüzünden düşerse bir kez düzeltir; yine olmazsa siler ve nedenini rapora yazar.
6. Raporu `backend/src/test/resources/agent/raporlar/rapor-YYYY-AA-GG-SSDD.md` dosyasına yazar.
7. Pipeline'da geçen testleri ve raporu ayrı bir dala koyup pull request açar. `main`'e kullanıcı merge ederse girer.

**Sınırlar** (bir çalışma için)

| Sınır | Değer |
|---|---|
| Yeni test | En çok 5 |
| Düzeltme | Test başına 1 |
| Gemini'ye istek | En çok 50 |
| Süre | En çok 15 dakika |

Sınır dolunca ajan yeni teste başlamaz; o ana kadar geçen testlerle raporunu yazar.

- Yalnız `unit/agent/`, `integration/agent/` ve `e2e/agent/` içine yeni test, `raporlar/` içine yeni rapor yazar. Kaynak koda, mevcut testlere, kabul edilmiş ajan testlerine, `support/`'a ve ayarlara dokunamaz.
- Bu sınırları prompt'a ek olarak program da korur: başka yere yazdırmaz, iş bitince başka dosya değiştiyse aşamayı düşürür.
- Gemini ücretsiz kullanımda dakikada 250 bin token kabul eder. Bütün kod tek istekte bunu aşabildiği için istek ikiye bölünür. En büyük istek 200 bini geçerse rapora uyarı yazılır.
- Ana model beklenip yeniden denenince de cevap vermezse veya günlük sınırı dolarsa yedek modele geçilir; kullanılan modeller raporda yazar. Anahtar yanlışsa geçilmez.
- `.env` ve gizli değerler yapay zekâya gönderilmez; ajanın yazdığı test çalışırken bunları göremez.

**Yayın ne zaman durur**

- Test, uygulamanın gereksinime uymadığını gösterirse. Bu testin kodu projeye eklenmez, raporda durur. Yanlış alarm yayını durdurmasın diye test, beklenen sonucun kontrolünde iki kez düşmeli ve iddia, onu çürütmeye çalışan iki ayrı soruda da doğrulanmalıdır. Doğrulanmayan iddianın testi silinir, nedeni rapora yazılır.
- Yazılan testlerin hiçbiri çalışmazsa.
- İki model de cevap vermezse veya ajan izinli klasörlerin dışına yazarsa.

Eksik test bulunmazsa veya bulunanların hepsi zaten sınanıyorsa aşama geçer. Testler bittikten sonra yalnız rapordaki yorum veya yeni JaCoCo yüzdesi alınamazsa da geçer; rapora yazılır. Son değişiklik yalnız ajanın dosyalarıysa ajan yeni test yazmadan geçer. Kapatılan pull request'lerdeki testler yeniden önerilmez.

JaCoCo'nun yüzdesi yalnız bilgi verir; yayını durdurmaz.

## 3. aşama: kalan ekranlar

Süre yettikçe, bu sırayla eklenir. Önemli akışların Selenium testi sayfayla birlikte yazılır.

| No | İş | Ekran | Rol | Durum |
|---|---|---|---|---|
| 3.1 | İşletmem: başvuru ve işletme bilgileri | 16 | Sahip | Bitti |
| 3.2 | Sahalar ve saha düzenleme: bilgiler, fotoğraf, saatler, fiyatlar | 18, 19 | Sahip, çalışan | Bitti |
| 3.3 | Yorumlar ve cevap; rezervasyon ayrıntısına "Değerlendir" | 9, 12 | Hepsi | Bitti |
| 3.4 | İlanlar, ilan ayrıntısı, ilan açma; rezervasyon ayrıntısına ilan satırı | 13, 14, 15, 12 | Oyuncu | Bitti |
| 3.5 | Hesabım ve parola sıfırlama | 5, 3 | Hepsi | Bitti |
| 3.6 | Kullanıcılar | 23 | Yönetici | Bitti |
| 3.7 | Şikâyetler; yorumlarda ve ilan ayrıntısında şikâyet bayrağı | 24, 9, 14 | Yönetici; şikâyet eden: oyuncu, sahip, çalışan | Bitti |
| 3.8 | Raporlar | 21 | Sahip | Bitti |
| 3.9 | Çalışanlar ve daveti kabul etme | 20, 4 | Sahip, davetli | Bitti |
| 3.10 | Bildirimler; menüde okunmamış sayısı | 6 | Oyuncu, sahip, çalışan | Bitti |

Onaylı sahip İşletmem'i ve Çalışanlar'ı, oyuncu "Çalışan davetini kabul et"i Hesabım'dan açar. Girişsiz kişi daveti Giriş'teki "Davet kodum var" ile açar.

## Bitti sayılma şartları

- Sayfa tarayıcıda gerçek backend'le denendi; başarılı, hatalı, yükleniyor ve boş durumları görüldü.
- Geniş ekranda ve telefon genişliğinde taşma yok.
- Role kapalı sayfa açılmıyor; yetkiyi yine backend denetliyor.
- `./mvnw test` ve `./mvnw test -Pe2e` geçiyor.

""