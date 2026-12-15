# Arabam Multimedya (Android 6+, 9", 1280x720 ve altı)

Bölünmüş ana ekran (Poweramp paneli + çevrimdışı harita/hız), İnternet Radyo, IPTV (ayrı tam ekran), Video Klip oynatıcı,
LocalSend uyumlu dosya aktarımı.

## APK'yı derleme (bilgisayara bir şey kurmadan)
1. github.com'da ücretsiz hesap aç → New repository (ör. `arabam`).
2. Bu klasörün İÇİNDEKİLERİ (app/, .github/, build.gradle.kts ...) depoya yükle (Add file → Upload files).
3. Üstte **Actions** sekmesi → "APK derle" iş akışı kendiliğinden çalışır (ya da Run workflow).
4. Bitince çalıştırmanın sayfasında **Artifacts → ArabamMultimedya-APK** dosyasını indir, zip'ten çıkan `.apk`'yı multimedyaya kur.
5. Derleme hata verirse Actions günlüğündeki kırmızı hatayı bana gönder, düzeltirim.

## Multimedyada ilk kurulum
- İzinleri ver (konum = hız için, depolama = harita/video/dosya için).
- Harita: `turkey.map` dosyasını `Download/ArabamMap/` içine koy (⚙ → Haritayı indir ya da telefondan Dosya Aktarımı ile gönder).
- Poweramp kurulu olmalı. Müzik çalarken sol panel şarkıyı gösterir.
- Rota (adım adım yönlendirme) için Organic Maps veya OsmAnd kur; "ROTA" düğmesi onu açar.
