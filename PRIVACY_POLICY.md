# Privacy Policy — Mewori

**Effective Date:** December 17, 2026  
**Developer:** Tempestian  
**Application ID:** `com.tempestian.mewori`  
**Contact:** bayrambaglartr@gmail.com  
**Source Code:** https://github.com/tempestian/Mewori

---

## English

### 1. Overview (Offline-First, Zero Data Collection)
Mewori is an offline-first daily planner, alarm/reminder manager, and personal diary app. **We do not collect, store, sell, or transmit your personal data to any developer server or third party.**

- No user accounts or cloud sync servers.
- No advertisements, ad SDKs, analytics, or crash-tracking trackers.
- All notes, tasks, reminders, drawings, photos, voice notes, diary entries, and preferences stay exclusively on your device.

### 2. Optional Cycle Tracking (Health Data)
Mewori includes an **optional** menstrual cycle tracking feature that is turned off by default unless enabled by the user.
- All cycle logs and predictions are calculated and stored **locally on your device only**.
- Cycle data is never uploaded, shared, or processed on external servers.
- You can disable cycle tracking or delete all cycle logs at any time inside Mewori's Settings.

### 3. Permissions & Why Mewori Requests Them
Every permission is used strictly for on-device user-facing features:

- **Notifications (`POST_NOTIFICATIONS`):** Display scheduled task, reminder, and special-day alarms.
- **Exact Alarms (`SCHEDULE_EXACT_ALARM`) & Full-Screen Intent (`USE_FULL_SCREEN_INTENT`):** Ring alarms at the exact scheduled minute and show the alarm screen over the lock screen.
- **Foreground Service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`), Vibration (`VIBRATE`), Wake Lock (`WAKE_LOCK`), Boot Completed (`RECEIVE_BOOT_COMPLETED`):** Play the alarm sound reliably while an alarm is ringing and restore your scheduled alarms after a phone restart.
- **Camera (`CAMERA`):** Optional — only used when you choose to take a photo directly inside a daily page or diary entry. Photos are saved privately in the app's local storage.
- **Microphone (`RECORD_AUDIO`):** Optional — only used when you record a voice note inside a daily page. Audio files remain strictly on your device.
- **Audio Files (`READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` on Android 12 and below):** Optional — only used when you pick a custom local ringtone/alarm sound.
- **Biometrics (`USE_BIOMETRIC`):** Optional — used only if you enable App Lock, handled directly by the Android operating system; Mewori never accesses or stores biometric data.
- **Internet (`INTERNET`):** Optional on-demand link previews only. When you write or attach a web URL (`http://` or `https://`) in a note or diary entry, Mewori may fetch the webpage's title and Open Graph preview image directly from that destination URL. No requests are ever sent to developer servers.

### 4. Local Backups & Data Deletion
- **Backups (`.mewori`):** You can manually export an offline backup (plain or password-encrypted with AES-256-GCM) to a folder of your choice. You have full control over exported backup files.
- **Data Deletion:** Because all data is stored locally on your device, you can delete individual items inside the app, clear app data in Android Settings, or uninstall Mewori to permanently erase all locally stored data.

### 5. Children's Privacy
Mewori does not knowingly collect personal information from anyone, including children under 13, as no personal data is collected or transmitted by the app.

### 6. Changes & Contact
If this Privacy Policy is updated in future versions, the updated version will be published at this URL with a new effective date. For any privacy questions, contact **bayrambaglartr@gmail.com** or open an issue at https://github.com/tempestian/Mewori/issues.

---

## Türkçe (Gizlilik Politikası)

**Yürürlük Tarihi:** 17 Aralık 2026  
**Geliştirici:** Tempestian  
**İletişim:** bayrambaglartr@gmail.com

### 1. Genel Bakış (Tamamen Çevrimdışı, Sıfır Veri Toplama)
Mewori; çevrimdışı çalışan bir günlük planlayıcı, alarm/hatırlatıcı yöneticisi ve kişisel günlük uygulamasıdır. **Hiçbir kişisel verinizi geliştirici sunucularına veya üçüncü taraflara toplamaz, saklamaz, satmaz veya iletmez.**

- Hesap oluşturma veya bulut sunucusu yoktur.
- Reklam, reklam SDK'sı, analitik veya takip aracı içermez.
- Tüm notlar, görevler, çizimler, fotoğraflar, sesli notlar, günlükler ve ayarlar yalnızca kendi cihazınızda saklanır.

### 2. İsteğe Bağlı Döngü Takibi (Sağlık Verisi)
Mewori, kullanıcı isterse açabildiği isteğe bağlı bir döngü takibi özelliği sunar.
- Tüm döngü kayıtları ve tahminleri **yalnızca cihaz içinde** hesaplanır ve saklanır; dış sunuculara gönderilmez.
- Dilediğiniz zaman Ayarlar üzerinden döngü takibini kapatabilir veya tüm kayıtları silebilirsiniz.

### 3. İzinler ve Kullanım Amaçları
- **Bildirimler, Tam Zamanlı Alarmlar, Tam Ekran Alarm, Ön Plan Servisi, Titreşim, Başlangıçta Çalıştırma:** Kurduğunuz alarmların ve hatırlatıcıların tam saatinde çalması ve telefon yeniden başladığında yeniden planlanması için kullanılır.
- **Kamera & Mikrofon:** İsteğe bağlıdır; yalnızca uygulama içinden fotoğraf çektiğinizde veya sesli not kaydettiğinizde kullanılır ve dosyalar yalnızca cihazda saklanır.
- **Ses Dosyaları Erişimi:** İsteğe bağlıdır; özel alarm sesi seçmek istediğinizde kullanılır.
- **Biyometri:** İsteğe bağlı Uygulama Kilidi içindir; doğrulama tamamen Android sistemi tarafından yapılır, biyometrik verilere erişilmez.
- **İnternet İzni:** Yalnızca not veya günlük içine bir web bağlantısı (`http://` / `https://`) yazdığınızda ilgili sayfanın başlık/önizleme bilgisini doğrudan o adresten çekmek için kullanılır. Geliştirici sunucusuna hiçbir veri gönderilmez.

### 4. Yedekleme ve Veri Silme
- İsteğe bağlı olarak AES-256-GCM şifreli veya şifresiz `.mewori` yedeği alabilirsiniz; yedek dosyalarının kontrolü tamamen sizdedir.
- Tüm veriler cihaz içinde saklandığı için uygulama içinden kayıtları silebilir, Android Ayarları'ndan uygulama verilerini temizleyebilir veya uygulamayı kaldırarak tüm verileri kalıcı olarak silebilirsiniz.

---

## Deutsch (Datenschutzerklärung)

**Stand:** 17. Dezember 2026  
**Entwickler:** Tempestian  
**Kontakt:** bayrambaglartr@gmail.com

Mewori ist eine vollständig offline arbeitende Planer-, Erinnerungs- und Tagebuch-App. **Wir erheben, speichern, verkaufen oder übermitteln keinerlei personenbezogene Daten an Entwickler-Server oder Dritte.**

- Keine Benutzerkonten, keine Werbung, keine Analyse- oder Tracking-SDKs.
- Alle Notizen, Aufgaben, Zeichnungen, Fotos, Sprachnotizen, Tagebucheinträge und optionalen Zyklusdaten bleiben ausschließlich lokal auf Ihrem Gerät.
- Die optionale Internetberechtigung wird ausschließlich bei Bedarf genutzt, um für von Ihnen eingefügte Weblinks eine Titel-/Linkvorschau direkt von der jeweiligen Zielseite abzurufen.
- Alle lokalen Daten können jederzeit direkt in der App, über die Android-App-Einstellungen oder durch Deinstallation vollständig gelöscht werden.
