<p align="center">
  <img src="docs/assets/mewori_logo.png" alt="Mewori Logo" width="160" />
</p>

<h1 align="center">Mewori</h1>

<p align="center">
  <a href="README.md">English</a> · <strong>Türkçe</strong> · <a href="README.de.md">Deutsch</a>
</p>

<p align="center">
  Sıcak Material 3 tasarımına sahip, tamamen cihaz içi çalışan kişisel <strong>planlayıcı, hatırlatıcı ve hatıra defteri</strong>.<br />
  Hesap yok, reklam yok, bulut yok, takip yok — tüm planların, alarmların ve anıların yalnızca kendi cihazında kalır.
</p>

---

## Ekran Görüntüleri

<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/tr/01_calendar.png" alt="Takvim" width="250" /><br /><sub><b>Takvim</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/tr/02_daily_planner.png" alt="Ajanda Defteri" width="250" /><br /><sub><b>Ajanda Defteri</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/tr/03_diary_entry.png" alt="Hatıra Defteri" width="250" /><br /><sub><b>Hatıra Defteri</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/tr/04_planned_upcoming.png" alt="Planlananlar ve Hatırlatmalar" width="250" /><br /><sub><b>Planlananlar &amp; Hatırlatmalar</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/tr/05_sticker_picker.png" alt="Çıkartma Paketleri" width="250" /><br /><sub><b>7 Paket · 140 Çıkartma</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/tr/06_amoled_dark.png" alt="AMOLED Siyah Tema" width="250" /><br /><sub><b>AMOLED Siyah Tema</b></sub></td>
  </tr>
</table>

## Özellikler

- **Senkronize Planlama & Hatırlatıcı Sistemi:** **Takvim**, **Günlük Ajanda**, **Planlananlar** ve **Ana Ekran Widget'ları** üç net kayıt türüyle tam senkronize çalışır:
  - **Görevler:** Her zaman tiklenebilir (`✓`), kesin alarmlar (`setAlarmClock`), tam ekran alarm uyarısı ve günlük / hafta içi / hafta sonu / özel haftalık günler / aylık / yıllık tekrarlama desteği (gün bazlı bağımsız tamamlama).
  - **Hatırlatmalar:** Kira, fatura, randevu ve rutinler için — ödeyince işaretlemek istersen isteğe bağlı **tik kutusu**, istemezsen yalnızca alarm/bilgi hatırlatıcısı.
  - **Özel Günler & Döngü Takibi:** Doğum günü, yıldönümü ve önemli tarihler için geri sayım (*"X gün kaldı"*) ve önceden hatırlatma; ayrıca isteğe bağlı regl/döngü takibi.
- **Ayrıştırılmış Çift Defter Deneyimi:**
  - **Ajanda Defteri (Günlük Plan):** Çizgili, noktalı, kareli, lavanta ve sakura sayfa şablonları, satıra oturan yazım, serbest çizim tuvali (kalem, kurşun kalem, fosforlu, silgi, geri/ileri al), sesli notlar, Polaroid medya kartları ve 3D sayfa çevirme veya dikey kaydırma.
  - **Hatıra Defteri (Günlük):** 6 farklı ruh hali ve filtreleme, çizgili / noktalı / sade hatıra kağıdı, medya ekleri ve ilgili günleri birbirine bağlayan **çift yönlü bağlı anılar**.
- **7 Paket · 140 Özel Vektör Çıkartma:** Hem Ajanda hem Hatıra Defteri üzerinde sürükle, boyutlandır, döndür, çevir ve kilitle desteğiyle Açık ve AMOLED kağıtlarda net görünen 140 özel vektör çıkartma (*Mewori Kedileri, Anı & Ruh Hali, Ajanda & Washi, Mevsimsel & Sakura, Kafe & Fincanlar, Kurabiye Karakterler, Suratlı Pastalar*).
- **Temalar, Kağıt Tonu & Widget'lar:** Varsayılan **Klasik Defter Kağıdı** veya **Temaya Uyumlu Kağıt** seçeneği; 7 el yapımı tema + Android 12+ Duvar Kağıdı dinamik rengi (Açık, Koyu ve saf siyah AMOLED); 4 tema uyumlu ana ekran widget'ı (**Bugün**, **Planlananlar**, **Günlük & Haftalık Ruh Hali** ve **Döngü Takibi**).
- **Gizlilik, Arama & Doğrulamalı Yedekleme:** Görev, hatırlatma, günlük, medya açıklaması, sesli not ve `#etiket` içinde anlık arama; isteğe bağlı biyometrik/PIN kilit; yerel depolama ve önbellek yönetimi; SHA-256 doğrulamalı ve isteğe bağlı AES-256-GCM şifreli yerel `.mewori` yedekleme ve geri yükleme (eski `.zip` yedekleriyle uyumlu).
- **Çoklu Dil Desteği:** Uygulama içi **Türkçe**, **İngilizce** ve **Almanca** desteği.

## Teknik Bilgiler

- **Paket Adı (`applicationId`):** `com.tempestian.mewori`
- **Teknoloji Yığını:** Kotlin, Jetpack Compose, Material 3, Hilt, Room (`v17`), DataStore, Coroutines/Flow — %100 açık kaynak AndroidX kütüphaneleri, sıfır kapalı kaynak SDK veya analitik.
- **Uyumluluk:** Android 8.0+ (`minSdk 26`, `targetSdk 36`).

## Derleme

### Gereksinimler

Mewori güncel bir Android derleme zinciri kullanır — yerel derleme hatalarının çoğu eski JDK, eksik SDK 36 veya uyumsuz Android Studio/Gradle sürümünden kaynaklanır:

- **JDK 17** (ör. Eclipse Temurin 17) — `JAVA_HOME` değişkeninin JDK 17'yi gösterdiğinden emin olun.
- **Android SDK Platform 36** ve **Build-Tools 36** (`compileSdk 36`, `targetSdk 36`) — `ANDROID_HOME` ortam değişkenini ayarlayın veya proje kökünde `sdk.dir=/android/sdk/yolu` içeren `local.properties` dosyası oluşturun.
- **Gradle Wrapper (`./gradlew`):** Sistemdeki Gradle yerine mutlaka repodaki `./gradlew` betiğini kullanın (`Gradle 9.6.0`, `AGP 9.5.3`, `Kotlin 2.4.10`, `KSP 2.3.12`). Android Studio ile açacaksanız AGP `9.5+` destekli bir sürüm gerekir.

### Komutlar

Debug APK derlemek için:

```bash
./gradlew assembleDebug
```

Birim testlerini çalıştırmak için:

```bash
./gradlew testDebugUnitTest
```

F-Droid ve tekrarlanabilir derleme uyumlu imzasız Release APK üretmek için (`dependenciesInfo` ve `vcsInfo` kapalıdır):

```bash
./gradlew assembleRelease -PmeworiVersionName=0.6.0 -PmeworiVersionCode=30
```

> **Tekrarlanabilir Derleme (Reproducible Builds) & SHA-256 Notu:** Yereldeki `local.properties` gibi dosyalar APK çıktısına girmez. Resmî GitHub Release APK'sı projenin özel release anahtarıyla imzalandığı için imzasız APK ile ham SHA-256 değeri farklı olur; bit-bit doğrulama için imzasız çıktıları karşılaştırabilir veya F-Droid'in kullandığı `apksigcopier` aracıyla resmî APK'nın imzasını kendi derlediğiniz imzasız APK'ya kopyalayıp SHA-256 eşleşmesini doğrulayabilirsiniz.

GitHub Releases üzerinde imzalı APK yayınlamak için **Actions → Build & Publish APK Release → Run workflow** iş akışını `version_name` ve `version_code` parametreleriyle manuel tetikleyebilirsiniz.

## Teşekkürler

- Hata geri bildirimleri ve önerileri için **[mkkurisu](https://github.com/mkkurisu)**'ya teşekkürler.
- Çıkartma önerileri ve yaratıcı fikirleri için **Elif ❤️**'e teşekkürler.

## Lisans

Apache 2.0 — detaylar için [LICENSE](LICENSE) dosyasına bakın.
