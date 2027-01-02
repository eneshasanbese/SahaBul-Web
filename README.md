# SahaBul-Web

[![Pipeline](https://github.com/eneshasanbese/SahaBul-Web/actions/workflows/pipeline.yml/badge.svg?branch=main)](https://github.com/eneshasanbese/SahaBul-Web/actions/workflows/pipeline.yml)

SahaBul, halı saha işletmelerini tek yerde toplayan bir rezervasyon uygulamasıdır. Oyuncu, sahaların boş saatlerini görür ve kimseyi aramadan yerini ayırtır. Bu depoda uygulamanın backend'i, web arayüzü, testleri ve her değişikliği sınayıp yayına alan CI/CD pipeline'ı bulunur.

**Canlı site:** https://sahabul.onrender.com

Bir süre kullanılmayan site uyur; ilk açılış bir dakikadan uzun sürebilir. Ödeme test ortamıdır, para çekilmez. **Gerçek kart bilgisi girmeyin.**

| Rol | Ne yapar |
|---|---|
| Oyuncu | Saha arar, rezervasyon ve ödeme yapar, yorum yazar, maçına oyuncu arar |
| İşletme sahibi | Sahalarını, fiyatlarını ve çalışanlarını yönetir, takvimi ve raporları görür |
| Çalışan | Takvimi ve saha bilgilerini yönetir, telefonla gelen rezervasyonu girer |
| Sistem yöneticisi | İşletme başvurularını, kullanıcıları ve şikâyetleri inceler |

## Pipeline

```text
Commit → Build → Unit → Integration → E2E → AI Agent → Deploy
```

`main` dalına kod gönderilince [GitHub Actions](.github/workflows/pipeline.yml) kendiliğinden başlar. Her aşama bir öncekini bekler; biri düşerse sonrakiler çalışmaz ve yayın yapılmaz.

| Aşama | Ne yapar |
|---|---|
| Build | Web arayüzünü derler |
| Unit | İş kurallarını tek başına sınar (JUnit, yaklaşık 300 test) |
| Integration | API'yi, yetkileri ve veritabanını gerçek PostgreSQL ile sınar (yaklaşık 1.140 test) |
| E2E | Kullanıcının adımlarını gerçek Chrome'da dener (Selenium, yaklaşık 220 test) |
| AI Agent | Eksik testleri bulur, yazar, çalıştırır ve raporlar |
| Deploy | Render'da yayınlar, sitenin cevap verdiğini doğrular |

Test raporları ve düşen E2E testlerinin ekran görüntüleri, ilgili çalışmanın sayfasından indirilir. Hatanın yayını durdurduğu bir örnek: [25 numaralı çalışma](https://github.com/eneshasanbese/SahaBul-Web/actions/runs/53106803535).

## AI Agent

Ajan bir Java programıdır ve Google Gemini kullanır.

1. Gereksinimleri, kaynak kodu, mevcut testleri ve JaCoCo ölçümünü okur; testi olmayan kuralları bulur.
2. Kuralı zaten sınayan bir test yoksa yeni test yazar ve çalıştırır.
3. Test düşerse çıktıyı ve logları inceler. Hata testteyse bir kez düzeltir; uygulamadaysa olası nedenini yazar ve yayını durdurur.
4. Geçen testleri ve raporunu pull request olarak açar. Testler ancak onaylanırsa projeye girer.

Kaynak kodu ve mevcut testleri değiştiremez. Bir çalışmada en çok 5 test yazar.

- [Ajanın programı](ai-agent/src/main/java/com/sahabul/agent)
- [Prompt'ları](backend/src/test/resources/agent)
- [Örnek raporları](backend/src/test/resources/agent/raporlar)
- [Akışı ve sınırları](WEB-PLAN.md#ai-agent-testi)

## Teknolojiler

| Alan | Kullanılan |
|---|---|
| Backend | Java 21, Spring Boot 4, PostgreSQL |
| Web arayüzü | React, TypeScript, Vite |
| Test | JUnit, Testcontainers, Selenium, JaCoCo |
| Yayın | GitHub Actions, Docker, Render, Neon |

## Klasörler

```text
backend/    Spring Boot API ve bütün testleri
web/        React arayüzü; derlenen sayfaları backend sunar
ai-agent/   eksik testleri yazan ajan
.github/    pipeline ve yayın betikleri
```

## Bilgisayarda çalıştırma

Java 21, Node.js 24 ve Docker gerekir; E2E testleri için Chrome da kurulu olmalıdır.

1. `backend/.env.example` dosyasını `backend/.env` adıyla kopyalayıp doldurun. Değerlerin anlamı [mimari dokümanındadır](https://github.com/eneshasanbese/SahaBul/blob/main/docs/03-technical-architecture.md#env). Yerel veritabanının adresi `jdbc:postgresql://localhost:5433/sahabul` olur.
2. `backend/` içinde veritabanını ve backend'i başlatın:

   ```bash
   docker compose up -d
   ./mvnw spring-boot:run
   ```

3. Başka bir terminalde, `web/` içinde arayüzü başlatın ve http://localhost:5173 adresini açın:

   ```bash
   npm ci
   npm run dev
   ```

Testler `backend/` içinde çalıştırılır. Docker açık olmalıdır; E2E'den önce `web/` içinde `npm ci` ve `npm run build` gerekir.

```bash
./mvnw test -Punit
./mvnw test -Pintegration
./mvnw test -Pe2e
```

## Mobil uygulama ve dokümanlar

Android uygulaması aynı backend'e bağlanır. Kodu, gereksinimler, veritabanı tasarımı ve ekranlar [SahaBul](https://github.com/eneshasanbese/SahaBul) deposundadır.
