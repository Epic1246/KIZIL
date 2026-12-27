<div align="center">

# 紅 · KIZIL KILIÇ

### *Kılıcın ritmini oku. Tam temas anında blokla. Beş efsanevi rakibi aş.*

<p>
  <a href="https://github.com/Epic1246/KIZIL/releases/latest">
    <img src="https://img.shields.io/github/v/release/Epic1246/KIZIL?style=for-the-badge&color=C8282B&label=SON%20S%C3%9CR%C3%9CM&logo=android&logoColor=white" alt="Son Sürüm Release APK" />
  </a>
  <img src="https://img.shields.io/badge/Android-API%2024%2B-1E1E24?style=for-the-badge&logo=android&logoColor=3DDC84" alt="Android API 24+" />
  <img src="https://img.shields.io/badge/Kotlin%20%2B%20Compose-Canvas%20Engine-1E1E24?style=for-the-badge&logo=kotlin&logoColor=7F52FF" alt="Kotlin + Jetpack Compose" />
  <img src="https://img.shields.io/badge/120Hz%20%7C%20R8-Optimize%20Release-1E1E24?style=for-the-badge&logo=lightning&logoColor=F5C842" alt="120Hz & R8 Optimize" />
  <img src="https://img.shields.io/badge/%C3%87evrimd%C4%B1%C5%9F%C4%B1-Tek%20Oyunculu-1E1E24?style=for-the-badge" alt="Çevrimdışı" />
</p>

<p>
  <a href="https://github.com/Epic1246/KIZIL/releases/latest">
    <strong>⬇️ SON SÜRÜM RELEASE APK'YI İNDİR (LATEST)</strong>
  </a>
  &nbsp;·&nbsp;
  <a href="#-5-efsanevi-boss">⚔️ Boss'lar</a>
  &nbsp;·&nbsp;
  <a href="#-kontroller--dövüş-sistemi">🎮 Kontroller</a>
  &nbsp;·&nbsp;
  <a href="#️-yerel-derleme--geliştirme">🛠️ Derleme</a>
</p>

<img src="app/src/main/res/drawable-nodpi/anime_bg_ronin.webp" alt="Kızıl Kılıç — Güneş Altında Kılıç Düellosu" width="100%" />

</div>

---

## 🔥 Kızıl Kılıç Nedir?

**Kızıl Kılıç**, hiçbir harici oyun motoru kullanmadan saf **Kotlin** ve **Jetpack Compose `Canvas`** üzerinde sıfırdan inşa edilmiş, **120Hz/144Hz** yüksek yenileme hızı destekli, tamamen çevrimdışı bir **2D Anime Boss Rush** kılıç düellosu oyunudur.

Tek bir kural vardır: **rastgele tuşlara basan kaybeder, çeliğin ritmini okuyan kazanır.**

- **⚡ Kusursuz Ritim-Blok (Parry) Sistemi:** `-150ms / +120ms` hassas blok penceresi, her başarılı blokta **`+5 HP`** yenileme ve spam engelleyici akıllı bekleme süresi. Bir kombonun tamamını kusursuz blokladığında zaman ağırlaşır (**Ağır Çekim Karşı Darbe**) ve rakibin sersemler!
- **🎨 El Çizimi 2D Anime Hibrit Görseller:** Parça bazlı kemik iskeleti animasyonları, kılıç parıltı izleri, dinamik kamera yakınlaştırma/uzaklaştırma ve her boss'a özel atmosferik gündüz/gökyüzü/uzay arenaları.
- **🔊 Gerçekçi Dövme Çelik Ses Tasarımı:** Çarpışan katana tınıları, melek koro-kristal uyarıları, kozmik yankılar ve düşük gecikmeli `SoundPool` ses motoru.
- **📜 Minimalist Krem Arayüz & 6 Adımlı Canlı Eğitim:** İlk açılışta gerçek zamanlı pratikle blok, saldırı, zıplama, basılı eğilme ve kaçınmayı öğreten hızlı eğitim; sıralı kalıcı boss ilerlemesi ve meydan okuyanlar için **Zor Mod (Hard Mode)**.

---

## ⚔️ 5 Efsanevi Boss

Her boss yenildiğinde sıradaki rakibin kilidi kalıcı olarak açılır. Hiçbiri birbirinin tekrarı değildir — her düello kendi kurallarını ve final sınavını getirir:

| # | Rakip | Unvan | Faz | Öne Çıkan Mekanikler & Final Sınavı |
| :---: | :--- | :--- | :---: | :--- |
| **I** | **KARAN** | *Kızıl Ronin* | `3` | Ağır nodachi komboları, önlenemez kızıl saplama, gökten inen şok dalgası, uzun büyü ışını ve finalde ivmelenerek parmak sınırlarını zorlayan **99 Vuruş — "Sonsuz Kıyamet"** fırtınası. |
| **II** | **YUKİNA** | *Beyaz Gölge* | `3` | Kiraz çiçeği Torii tapınağında yıldırım hızında kunoichi düellosu, Faz 2'de **İkiz Gölge** çift taraflı kıskacı ve Faz 3'te ekranı dolduran **100 Beden Fırtınası**. |
| **III** | **YOMİ** | *Zihin Okuyan* | `2` | Hamlelerini ve bloklarını anında okuyan tam maskeli rakip. Darbe aldığında yaptığın tüm hareket ve saldırıları **aynı hızda sana geri oynatır**; finalde **Zihin Kontrolü** ile tüm kontrollerini rastgele karıştırır! |
| **IV** | **SERAF** | *Gök Meleği* | `3` | Kristal tınılı 6–7 vuruşluk melek komboları, Faz 2'de **tam görünmezlik** (ses ipuçlarıyla `-165ms/+165ms` blok düellosu) ve Faz 3'te **bulutların üzerinde 4 yönlü gökyüzü uçuş savaşı**. |
| **V** | **ASTRALİS** | *Kozmik Varlık* | `5` | Samanyolu'nun ortasında 10 vuruşluk dev galaksi kılıcı, ağır çekimde devasa büyüyüp yeri sarsan **Dev Kozmik Eziş**, yüzlerce yıldızlı **Yıldız Yağmuru Bullet Hell** ve finalde önceki tüm bossların tavan portallarından indiği **Boyut Yarığı** gauntlet'i. |

> **💀 Zor Mod (Hard Mode):** Ana menüden açıldığında hasar artışı olmadan tüm bossların canı `+%40` yükselir, saldırı aralıkları `%48` kısalır, kılıç komboları uzar; Karan **125 vuruşa**, Yukina **125 klona**, Astralis ise **32 sn Yıldız Yağmuru** ve **16–20 Boyut Yarığı** dalgasına çıkar!

---

## 🖼️ Arenalardan Kareler

<table>
  <tr>
    <td width="50%">
      <img src="app/src/main/res/drawable-nodpi/anime_bg_ronin.webp" alt="Kızıl Ronin Karan Arenası" />
      <p align="center"><sub><strong>I · Kızıl Ronin Karan</strong> — Kızıl Akçaağaç Tapınağı</sub></p>
    </td>
    <td width="50%">
      <img src="app/src/main/res/drawable-nodpi/anime_bg_mind_reader.webp" alt="Zihin Okuyan Yomi Arenası" />
      <p align="center"><sub><strong>III · Zihin Okuyan Yomi</strong> — Aynalı Su Avlusu</sub></p>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="app/src/main/res/drawable-nodpi/anime_bg_angel_ground.webp" alt="Gök Meleği Seraf Arenası" />
      <p align="center"><sub><strong>IV · Gök Meleği Seraf</strong> — Göksel Bulut Mabedi</sub></p>
    </td>
    <td width="50%">
      <img src="app/src/main/res/drawable-nodpi/anime_bg_cosmic.jpg" alt="Kozmik Varlık Astralis Arenası" />
      <p align="center"><sub><strong>V · Kozmik Varlık Astralis</strong> — Samanyolu Boşluğu</sub></p>
    </td>
  </tr>
</table>

---

## 🎮 Kontroller & Dövüş Sistemi

Ekran üzerinde görüşü kapatan karmaşık sanal butonlar yoktur — tüm savaş doğal dokunma ve kaydırma hareketleriyle sıfır gecikmeli akışta oynanır:

| Hareket | Eylem | Ne Zaman Kullanılır? |
| :--- | :--- | :--- |
| **Sol Tarafa Dokun** | 🛡️ **Mükemmel Blok** *(+5 HP)* | Rakibin kılıcı tam temas anındayken dokun. Saldırıyı her zaman iptal eder; tüm komboyu bloklamak ağır çekim karşı darbe açar. |
| **Sağ Tarafa Dokun** | ⚔️ **Kılıç Saldırısı** | Sersemleyen veya açık veren boss'a 3'lü hızlı katana kombosu indir (havadayken hava kesişi yapar). |
| **↑ Yukarı Kaydır** | 🦘 **Zıplama** | Yer şok dalgalarının ve alçaktan gelen saldırıların üzerinden atla. |
| **↓ Aşağı Kaydır & Tut** | 🥷 **Basılı Eğilme** | Uzun süren büyü ışınları (`Arcane Beam`) ve melek uçuş dalışlarının altından geç. |
| **← / → Sola / Sağa Kaydır** | 💨 **Ani Kaçınma** | Bloklanamayan kırmızı darbelerden, dikey gökyüzü dalışlarından ve yıldız yağmurundan sıyrıl. |

---

## 📲 İndirme & Kurulum (Android)

1. **[Releases → Latest](https://github.com/Epic1246/KIZIL/releases/latest)** sayfasından en güncel **`KizilKilic-v1.0.x-release.apk`** dosyasını indirin.
2. Android cihazınızda APK dosyasına dokunup kurun *(gerekirse "Bilinmeyen kaynaklardan uygulama yükle" iznini onaylayın)*.
3. **Üstüne Kurulabilirlik (In-Place Upgrade):** Tüm GitHub Release sürümleri ve yerel Windows derlemeleri aynı kalıcı imza anahtarıyla (`upload` sertifikası) imzalanır. Yeni sürümleri eski uygulamayı **silmeden** ve boss ilerlemenizi kaybetmeden doğrudan üstüne kurabilirsiniz.

---

## 🛠️ Yerel Derleme & Geliştirme

### Teknoloji Yığını
- **Dil & UI:** Kotlin, Jetpack Compose (`Canvas` + `Material 3`), Kotlin Coroutines
- **Hedef Platform:** Android `minSdk 24` / `targetSdk 37` · `sensorLandscape` · 120Hz/144Hz dinamik yenileme hızı
- **Optimizasyon:** R8 kod küçültme & kaynak sıkıştırma (`isMinifyEnabled = true`, `isShrinkResources = true`), sıfır tahsisli sıcak döngü çizimi ve `Dispatchers.IO` asenkron asset/ses yükleme

### Windows (Tek Tıkla İmzalı Release APK)
```bat
build-release.bat
```
> `gradlew.bat`, özel imza değişkenleri verilmemişse `.github/ci-upload.keystore.b64` sertifikasını otomatik çözerek `app\build\outputs\apk\release\app-release.apk` dosyasını CI ile birebir aynı imzayla üretir.

### Linux / macOS (Test & Debug Derlemesi)
```bash
./gradlew :app:testDebugUnitTest assembleDebug
```

### Dokümantasyon (`docs/`)
Projenin tüm mimari, dövüş dengesi, boss tasarımı ve CI/imzalama detayları [`docs/`](docs/) dizininde tutulur:
- [`docs/architecture.md`](docs/architecture.md) — Katmanlar, oyun döngüsü ve ses motoru
- [`docs/combat-mechanics.md`](docs/combat-mechanics.md) — Blok penceresi, kombo/stagger ve hasar dengesi
- [`docs/boss-design.md`](docs/boss-design.md) — Tüm boss tasarımları ve yeni boss ekleme rehberi
- [`docs/animation-rendering.md`](docs/animation-rendering.md) — 2D anime iskelet, sprite bankası ve görsel kurallar
- [`docs/controls-input.md`](docs/controls-input.md) — Dokunma/kaydırma eşikleri ve giriş sistemi
- [`docs/ci-build-signing.md`](docs/ci-build-signing.md) — GitHub Actions R8 Release APK ve kalıcı imzalama
- [`docs/changelogs.md`](docs/changelogs.md) — Kronolojik sürüm geçmişi
