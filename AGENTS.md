# SahaBul-Web — Agent Talimatları

Bu depo SahaBul'un **tek backend'ini**, web arayüzünü, testlerini ve yayın hattını (pipeline) tutar. Mobil uygulama ile web arayüzü, yayındaki aynı backend'e bağlanır.

Bu dosya bu depoda çalışan bütün code agent'lar için tek talimat kaynağıdır. `CLAUDE.md` yalnız bu dosyayı içe aktarır.

## Kuralların kaynağı

Gereksinimler, mimari, tablolar, yetkiler, ekranlar ve prompt'lar [SahaBul](https://github.com/eneshasanbese/SahaBul) deposundadır; bilgisayarda bu klasörün yanındaki `../SahaBul` klasöründe durur.

| Ne | Nerede |
|---|---|
| Hangi prompt'un sırası geldiği, hangisinin backend olduğu | `../SahaBul/docs/prompts/RUNBOOK.md` |
| Uygulanacak prompt | `../SahaBul/docs/prompts/NN-<konu>.md` |
| Ortak kurallar | `../SahaBul/docs/01`–`06` |

- Kod yazmadan önce RUNBOOK, sıradaki prompt ve prompt'un "Önce oku" bölümündeki dokümanlar okunur.
- Dokümanlar ve prompt'lar buraya **kopyalanmaz**; değişiklik SahaBul'daki aslında yapılır.
- RUNBOOK'taki backend sorusunun bu depodaki cevabı bellidir: **kendi backend'imiz**. Yeniden sorulmaz.
- Burada türü "Backend" olan prompt'lar ile 00 ve 39'un backend kısımları uygulanır. Mobil kod yazılmaz; `../SahaBul/mobile/` klasörüne dokunulmaz.
- Dokümanda yazmayan bir ürün veya teknoloji kararı tahmin edilmez, kullanıcıya sorulur.

## Depo haritası

```text
backend/                         Spring Boot API; klasörleri ../SahaBul/docs/03, 3. bölümdedir
web/                             web arayüzü (React); derlenen sayfaları backend sunar
ai-agent/                        eksik testleri yazan yapay zekâ ajanının Java programı; yayına girmez
Dockerfile                       yayınlanan tek imaj: web/ derlenir, backend/ ile birleşir
.github/workflows/pipeline.yml   testler ve yayın, sırayla (GitHub Actions)
.github/scripts/deploy.sh        Render'da yayını başlatır, sonucunu bekler
.github/scripts/agent-*.sh       AI Agent aşamasının hazırlığı ve pull request'i
WEB-PLAN.md                      web arayüzünün iş sırası ve durumu; arayüz işinden önce okunur
AGENTS.md                        bu kurallar
```

Prompt'lardaki `backend/...` yolları bu deponun kökünden başlar.

## Çalışma sırası

1. Sıradaki backend prompt'unu `backend/` içine uygulayın.
2. Unit ve integration testlerini aynı işte, [türünün klasörüne](#testler-ve-yayın) yazın.
3. Prompt'un kabul kriterlerini çalıştırın.
4. Kod prompt'tan farklı çıktıysa SahaBul'daki prompt'u düzeltin. API'nin adresi, isteği, cevabı veya hata kodu değiştiyse bu zorunludur; mobil uygulama prompt'a göre yazılır. Numaralı prompt'larda bu depodan söz edilmez.
5. RUNBOOK'ta satırın durumunu güncelleyin.

## Testler ve yayın

Testler türüne göre ayrılır; konu klasörleri türün içinde açılır (`integration/booking/` gibi):

```text
backend/src/test/java/com/sahabul/
  unit/          Spring veya veritabanı açmayan testler
  integration/   Spring veya veritabanı açan testler; PostgreSQL'i Testcontainers verir
  e2e/           Selenium testleri
  support/       ortak yardımcılar (sahte e-posta, ileri alınabilen saat, tarayıcı); test içermez
```

- Prompt'taki test yolu farklıysa **bu düzen geçerlidir**; prompt bunun için değiştirilmez. Prompt'ta `account/LoginTest.java` yazan API testi burada `integration/account/LoginTest.java` olur. Sınıf adı değişmez.
- Bir sınıfta iki tür test karışmaz. Spring açan tek bir test varsa sınıf `integration/` altındadır.
- Test sınıfının adı `Test` veya `Tests` ile biter; bitmezse koşmaz.
- Her testten önce `support/BackgroundWorkListener`, önceki testin arka planda süren işlerini (telefon bildirimi) bekler; yoksa bu işler `TRUNCATE` ile kilitlenebilir. Kendiliğinden çalışır, teste bir şey yazılmaz.

| Ne koşar | Komut (`backend/` içinde) |
|---|---|
| Unit | `./mvnw test -Punit` |
| Integration | `./mvnw test -Pintegration` |
| E2E | `./mvnw test -Pe2e` |
| Unit ve integration | `./mvnw test` |
| Seçilen sınıflar, türü ne olursa olsun | `./mvnw test -Dtest=LoginTest` |

- Testler koşarken JaCoCo, çalışan satırları `backend/target/jacoco.exec` dosyasında biriktirir. Rapor `./mvnw jacoco:report` ile çıkar: `backend/target/site/jacoco/index.html`. Baştan ölçmek için önce bu dosya silinir.
- `-Punit`, `integration/` ve `e2e/` dışında kalan her testi koşar; yanlış klasöre konan test atlanmaz.
- Türün hiç testi yoksa profil hata verir; boş aşama başarılı sayılmaz.

### E2E testleri

- Test sınıfı `support/BrowserTestBase`'ten türer. Bu sınıf backend'i geçici veritabanı ve sahte e-postayla başlatır; her test boş veritabanı ve yeni bir Chrome ile başlar. Bilgisayarda Chrome ve Docker olmalıdır.
- Testler `web/dist/` içindeki derlenmiş sayfaları açar. `web/` değiştiyse önce `web/` içinde `npm run build` çalıştırılır; sayfalar eskiyse testler hata verip bunu söyler.
- Öğeler yazısıyla veya CSS sınıfıyla değil, `data-testid` adıyla bulunur. Beklemek için `Thread.sleep` kullanılmaz; `find`, `click`, `waitForText`, `waitUntilGone` ve `waitForAddress` öğe veya sayfa beklenen duruma gelene kadar bekler.
- Konusu giriş olmayan test `loginAs` ile girişi hazır başlar.
- Düşen testin ekran görüntüsü `backend/target/surefire-reports/screenshots/` klasörüne kaydedilir.
- Tarayıcı görünmeden çalışır. İzlemek için: `./mvnw test -Pe2e -Dheadless=false`

### AI Agent

Eksik testleri Gemini'ye buldurup yazdırır, çalıştırır ve raporlar. Akışı, sınırları ve yayını ne zaman durdurduğu [WEB-PLAN.md](WEB-PLAN.md#ai-agent-testi)'dedir.

- Programı `ai-agent/`, prompt'ları ve raporları `backend/src/test/resources/agent/` içindedir. Yazdığı testler `unit/agent/`, `integration/agent/` ve `e2e/agent/` klasörlerine gider.
- Başlatma (`backend/` içinde): `./mvnw -q -f ../ai-agent/pom.xml compile exec:java`. Docker ve Chrome açık, `web/` derlenmiş, `backend/.env` dosyasında `GEMINI_API_KEY` dolu olmalıdır. JaCoCo ipucu için önce testler koşulur.
- Ajan çalışırken projede başka dosya değiştirilmez; değişirse ajan bunu izinsiz değişiklik sayar.
- Programın kendi testleri: `./mvnw -f ../ai-agent/pom.xml test`
- Sınırlar ve yasaklar yalnız prompt'ta değil, programda da korunur (`AgentFiles`, `CodeRules`, `ChangeGuard`, `Limits`). Biri değişirse WEB-PLAN.md de değişir.

### Pipeline

- Sıra: Build → Unit testleri → Integration testleri → E2E testleri → AI Agent testi → Deploy. Her aşama **ayrı job'dır** ve bir öncekini bekler (`needs`). Biri düşerse sonrakiler çalışmaz ve yayın yapılmaz.
- Build, web arayüzünü derler; derleme hatası varsa testler başlamaz.
- AI Agent aşaması gereksinimleri SahaBul deposundan, JaCoCo ölçümlerini önceki üç aşamadan alır. Geçen testleri ve raporu `ajan/...` dalına koyup pull request açar; `main`'e yazmaz. Yayın pull request'i beklemez. Rapor `ajan-raporu` dosyasında ve özet sayfasındadır.
- Son başarılı pipeline'dan beri yalnız ajanın dosyaları değiştiyse ajan yeni test yazmadan geçer. Kararı ve reddedilen testlerin listesini `.github/scripts/agent-prepare.sh` verir; pull request'i `agent-pull-request.sh` açar.
- E2E aşaması web arayüzünü kendi içinde yeniden derler, çünkü her aşama boş bir bilgisayarda başlar. Düşen testin ekran görüntüsü `e2e-raporu` dosyasındadır.
- Yayını yalnız pipeline başlatır; Render'ın kendi otomatik yayını kapalı durur.
- Render imajı depo kökünden derler: Root Directory boş, Dockerfile Path `./Dockerfile`. Prompt 03'teki `backend` kök klasörü bu depoda geçerli değildir; `web/` onun dışında kalır.
- `main` dalında `backend/`, `web/`, `ai-agent/`, `.github/` veya imaj dosyaları değişince başlar; Actions sekmesinden elle de başlatılabilir.
- GitHub'daki değerler: gizli `RENDER_API_KEY` ve `GEMINI_API_KEY`; değişken `RENDER_SERVICE_ID` ve `BACKEND_URL`. Settings → Actions → General altında "Allow GitHub Actions to create and approve pull requests" açık olmalıdır.
- Testler yayındaki backend'e ve veritabanına bağlanmaz.
- Pipeline'ı geçirmek için test silinmez, kapatılmaz veya gevşetilmez; hatanın nedeni düzeltilir.

## Test yazımı

Testleri kullanıcı derste anlatır; bu yüzden basit ve okunabilir yazılırlar. Değişen yalnız yazım biçimidir, yazılacak testlerin sayısı ve kapsamı azalmaz.

### Yazım

- Prompt'taki testlerin ve kabul kriterlerinin hepsi yazılır. Sadelik için test atlanmaz.
- Her test tek bir davranışı sınar. Testin içi "Hazırlık", "İşlem", "Kontrol" gibi başlık yorumlarıyla bölünmez.
- Test metodunun adı İngilizce ve kısadır. Üstüne `@DisplayName` ile ne sınadığı Türkçe, tek cümleyle yazılır. Örnek: `@DisplayName("Yanlış parolayla giriş yapılamaz")`.
- Test yukarıdan aşağı okununca anlaşılır. Daha basit bir yolu varken reflection, karmaşık stream, iç içe yardımcı metot veya özel test altyapısı kullanılmaz. Biraz tekrar, zor anlaşılan ortak koddan iyidir.
- Değişken adları açıktır. Bir sayının veya tarihin neden seçildiği belli değilse kısa bir Türkçe yorum yazılır.
- Karmaşık yazım zorunluysa (örneğin aynı anda iki rezervasyon denemesi) ne yaptığı test içinde kısa Türkçe yorumlarla anlatılır.

### Mevcut testleri değiştirme

- Bir kontrol kaldırılacaksa, gevşetilecekse veya beklenen sonucu değişecekse önce kullanıcıya sorulur: hangi test, şu an neyi kontrol ediyor, ne olacak ve neden. Kullanıcı onaylamadan yapılmaz.
- Yalnız yazımı değişen, aynı şeyi sınamaya devam eden testler için sorulmaz.
- Testlere dokunulan her işin sonunda kısaca yazılır: önceki ve sonraki test sayısı, kaçının geçtiği, kaldırılan veya değişen kontroller. Yoksa "Kaldırılan veya değişen kontrol yok" denir.

## İş sonu mesajı

Bir iş bitince testler çalıştırılır, sonuç yazılır ve durulur; sıradaki işe kullanıcı onaylayınca geçilir. Mesaj sade Türkçedir ve şunları içerir; içeriği olmayan madde için "yok" denir:

1. Agent'ın kendi verdiği kararlar ve nedenleri
2. Güncellenen doküman ve prompt'lar, neyin değiştiği
3. Güncellenmesi gerekip henüz güncellenmeyen yerler
4. Denenmeyen veya açık kalan konular
5. Kullanıcının yapması gerekenler

- Önemli bir ürün veya teknoloji kararı bu mesajda bildirilmez, işe başlamadan önce sorulur.
- Commit komutları prompt numarasına göre bölünüp mesajda verilir; komutları kullanıcı çalıştırır.

## Genel kurallar

- Parola, token, API anahtarı ve bağlantı bilgisi depoya, loga veya sohbete yazılmaz. Yerelde `backend/.env`, yayında Render ve GitHub'ın gizli değerleri kullanılır.
- Örnek ve test verilerinde gerçek kişi bilgisi kullanılmaz.
- Commit ve push yalnız kullanıcı istediğinde yapılır.
- Entity alanlarının enum'ları entity sınıfının içine veya `entity/` klasörüne yazılmaz; her biri `backend/src/main/java/com/sahabul/enums/` altında kendi dosyasındadır. `enum` Java'da ayrılmış sözcük olduğu için paket adı `enums`'tur.
- Kod adları İngilizce; kullanıcıya görünen metinler, dokümanlar ve kullanıcıyla konuşma Türkçedir.
