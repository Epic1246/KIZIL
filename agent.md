# Kızıl Kılıç — Kök Ajan Rehberi (`agent.md`)

Bu dosya, **Kızıl Kılıç** (Sinematik Gün Batımı Silüeti — Boss Rush Aksiyon Oyunu) projesi üzerinde herhangi bir değişiklik, yeni boss ekleme veya hata düzeltmesi yapmadan önce okunması gereken dokümanları yönlendiren merkezi indekstir.

## Değişiklik Yönlendirme Tablosu

Bir alt sistemde düzenleme yapmadan önce ilgili dokümanları **mutlaka** okuyun:

| Yapılacak Değişiklik Alanı | Okunması Gereken Dokümanlar |
| :--- | :--- |
| Yeni ekran, genel paket yapısı, oyun döngüsü, ses veya durum akışı | `docs/architecture.md` |
| Blok penceresi (`-100ms / +100ms`), hasar, kombo blok sayacı, ağır çekim karşı saldırı | `docs/combat-mechanics.md` |
| Çöp adam iskeleti, 60 FPS animasyon pozları, kılıç izi, kamera ve gün batımı sahnesi | `docs/animation-rendering.md` |
| Boss 1 (**Kızıl Ronin Karan**) saldırıları, Faz 2 dengesi veya yeni Boss ekleme | `docs/boss-design.md`, `docs/combat-mechanics.md` |
| Sol/Sağ dokunma bölgeleri, 4 yönlü kaydırma eşikleri, gecikmesiz giriş sistemi | `docs/controls-input.md` |
| GitHub Actions hızlı derleme, APK imzalama, sürüm numarası (`versionCode`) | `docs/ci-build-signing.md` |

## Güncelleme Kuralı

- Önemli bir mimari değişiklik yapıldığında veya bir bug çözüldüğünde:
  1. Kısa tek satırlık özetini aşağıdaki **Önemli Değişiklikler ve Çözülen Buglar** bölümüne ekleyin.
  2. Teknik neden, çözüm ve etkilenen parametreleri ayrıntılı olarak ilgili `docs/*.md` dosyasının altındaki kayıt bölümüne yazın.

---

## Önemli Değişiklikler ve Çözülen Buglar (Özet)

- **[v1.0 — İlk Kurulum]** Yatay (`sensorLandscape`) gün batımı silüet estetiği, 12+ eklemli 60 FPS çöp adam iskelet motoru, `-100ms / +100ms` gecikme tamponlu blok mekaniği, tam-kombo blok sonrası ağır çekim karşı saldırı, dokunmatik/kaydırma kontrol sistemi, prosedürel ses motoru ve 2 fazlı Boss 1 (**Kızıl Ronin Karan**) eklendi.
- **[Bug Fix — Başlatma Sırası NPE]** `CombatEngine` kurulumunda `rng` ve `state` başlatma sırasından kaynaklanan `NullPointerException` giderildi (ayrıntı: `docs/architecture.md`).
- **[v1.1 — GitHub Hızlı Derleme ve Kalıcı İmza]** Önbellekli GitHub Actions iş akışı (`.github/workflows/android-build.yml`), sabit sertifika ile üstüne kurulabilir APK imzalama ve otomatik artan `versionCode` eklendi (ayrıntı: `docs/ci-build-signing.md`).
- **[Bug Fix — GitHub Keystore Bulunamadı Hatası]** GitHub aktarımında `debug.keystore.base64` dışlandığı için `.github/ci-debug.keystore.b64` altında kalıcı CI imza anahtarı eklendi ve iş akışı buna bağlandı (ayrıntı: `docs/ci-build-signing.md`).
- **[v1.2 — Aydınlık Sahne, Hızlı Zıplama Fix ve 4 Vuruş Animasyon Ayarı]** Zıplayınca zeminin altına düşme bug'ı giderilip zıplama hızlandırıldı, gün batımı arka planı aydınlatıldı ve gerinmesi kısa/vuruşu izlenebilir 4 seçilebilir animasyon ayarı menüye eklendi (ayrıntı: `docs/combat-mechanics.md`, `docs/animation-rendering.md`).
- **[v1.3 — Güneşli Gündüz, Keskin İvme 4 Hız Ayarı, Mıknatıslı Mesafe, +5 Can Blok ve 99 Vuruşluk Kıyamet]** 3. Keskin İvme eğrisi sabitlenip menüye 4 saldırı hızı seçeneği eklendi, karakterlere mıknatıslı otomatik mesafe + daha estetik samuray silüeti tasarlandı, mevcut arka plan güneşli gündüz atmosferine dönüştürüldü, her blokta `+5` can yenileme, boss kombo numara sayacı (`1/3`) ve Faz 2 ölüme yakın korkunç tipografili **99 Vuruş** fırtınası eklendi (ayrıntı: `docs/combat-mechanics.md`, `docs/animation-rendering.md`, `docs/boss-design.md`).
- **[v1.4 — 1.25x Sabit Kılıç Hızı, Erken 99-Vuruş Hızlanması, Yukarı Ağırlıklı Varyasyonlar, Ani Blok Sekmesi & Boss Üstü 1/3 Kutusu]** Kılıç hızı `1.25x` (1. seçenek) olarak sabitlenip menüdeki geçici hız seçici kaldırıldı, 99 vuruşluk fırtına parmak spam temposuna 35–40. vuruşlarda ulaşacak şekilde hızlandırıldı, Boss kılıç komboları yukarıdan gelen çeşitli saldırılar + arada saplama + nadir alttan kesik olarak dengelendi, düşman kılıcındaki kızıl efekt inceltilip her blokta sonraki saldırıyı geciktirmeyen ani kılıç sekme animasyonu eklendi ve `1/3` sayacı Boss'un hemen üzerindeki kompakt kutuya taşındı (ayrıntı: `docs/combat-mechanics.md`, `docs/animation-rendering.md`, `docs/boss-design.md`).
- **[Bug Fix — Eksik `.env.example` Derleme Hatası]** `Secrets Gradle Plugin` tarafından `defaultPropertiesFileName = ".env.example"` olarak beklenen kök `.env.example` dosyası eksik olduğu için oluşan `Failed to notify project evaluation listener` / `FileNotFoundException` derleme hatası, yalnızca yorum satırları içeren `.env.example` eklenerek giderildi (ayrıntı: `docs/ci-build-signing.md`).
- **[v1.5 — Oyuncu 1.25x & Blok Önceliği, Zıplama/Işın Sıklığı, Metalik Ses, 99-Vuruş Görsel Senkronu, Kan/Parlama Efektleri & Detaylı Samuray Modellemesi]** Oyuncu vuruşları `1.25x` hızına çekildi ve blok her zaman temas öncesi atağı iptal ederken atak bloku asla bozamayacak şekilde önceliklendirildi; Boss zıplama (2–3x zincirli) ve uzun ışın saldırıları sıklaştırıldı, önlenemez saldırı ağırlaştırılıp ürkütücü tipografiyle eklendi, `1/3` kutusundaki iç kareler kaldırıldı, 99 vuruş başlığı küçültülmeden yukarı alındı ve vuruş-blok görsel zamanlaması normal saldırılarla birebir eşlendi; 44.1 kHz metalik kılıç/tatmin edici blok sesleri, blokta metalik parlama, kan/zemin lekesi efektleri ve katmanlı kimono/haori/hakama/o-yoroi samuray modellemesi (`CharacterRenderer`) eklendi (ayrıntı: `docs/combat-mechanics.md`, `docs/boss-design.md`, `docs/animation-rendering.md`, `docs/architecture.md`).
- **[v1.6 — Düşmanla Eşit 1.25x Ağır Oyuncu Saldırısı, Sert Gerçekçi Çelik Sesleri, Sık Boss Baskısı/Zıplama/Işın, Sağda Dev 99-Vuruş & Baş Üstü `危` Kanji Kaçınılmaz Darbesi]** Kahraman saldırı animasyonları düşmanla birebir aynı `1.25x` Keskin İvme ağırlığına (`0.528s / 0.496s / 0.592s`, `%80` temas) çekilerek blokla atak iptali gerçek anlamda taktiksel hâle getirildi; ses motoru rezonant *tachikaze* hava yarılması + sert dövme çelik çarpışması/kılıç sürtünmesi sentezine yükseltildi; Boss saldırı araları kısaltılıp zıplama ve ışın saldırıları daha da sıklaştırıldı; 99 vuruş korku tipografisi sağ kenara taşınıp dev boyuta (`84.sp`) büyütüldü; kaçınılmaz saldırı iki elli düz baş üstü infaz darbesine (**Kızıl İnfaz**) dönüştürülerek Boss'un başı üstünde kırmızı Japonca `危` Kanji işareti ve yalnızca sol/sağ kaydırarak kaçılabilen dikey darbe alanı eklendi (ayrıntı: `docs/combat-mechanics.md`, `docs/boss-design.md`, `docs/animation-rendering.md`, `docs/architecture.md`).
- **[Bug Fix — Başlangıçta Ana İş Parçacığı Bloklanması (`SurfaceSyncGroup 1000ms`)]** `CombatSoundEngine` kurucusunda 44.1 kHz tüm PCM ses tamponlarının senkron üretilmesi ve `CombatScreen` içinde arka plan görselinin ana iş parçacığında çözülmesi nedeniyle ilk karede oluşan `SurfaceSyncGroup` 1000ms zaman aşımı, ses sentezinin arka plan havuzuna (`SoundBank`), arka plan bitmap çözümlemesinin `Dispatchers.IO`'ya ve `hideSystemBars()` çağrısının `decorView.post` sonrasına taşınmasıyla giderildi (ayrıntı: `docs/architecture.md`).
- **[v1.7 — 0.50x Oyuncu Saldırı Hızı, Tam Blokta 3s Hasarsız Sersemletme, Boss Hasar Dengesi (10/25/20), Sık Kaçınılmaz & Büyük `危` Kanji, Dinamik Sağ/Sol Dev 99-Vuruş & Uzun Çınlamalı Metalik Kılıç Sesleri]** Kahraman vuruş hızı `0.50x`'e (`1.32s / 1.24s / 1.48s`) çekildi; kombonun tamamını bloklamak artık otomatik hasar vermeyip Boss'u `3.0` saniye sersemletir (`SERSEMLEDİ` sayacı + dönen yıldızlar); Boss 1 hasarları normal saldırılarda `10`, ışın/zıplama/kaçınılmaz ağır darbede `25`, 99-vuruş fırtınasında `20` olarak ayarlandı ve kaçınılmaz ağır vuruş sıklığı (`3.15f / 3.75f`) ile `危` Kanji belirginliği (~`1.8x` boyut + çift halka) artırıldı; 99-vuruş tipografisi `124.sp` dev boyuta büyütülüp Boss'un bulunduğu tarafa (sağdaysa sağ, soldaysa sol) dinamik hizalandı; kılıç/blok sesleri kısa tıklama yerine uzun süreli keskin metalik çınlamaya (`0.84–0.98s` blok, `0.28–0.42s` savurma/vuruş) dönüştürüldü (ayrıntı: `docs/combat-mechanics.md`, `docs/boss-design.md`, `docs/animation-rendering.md`, `docs/architecture.md`).




