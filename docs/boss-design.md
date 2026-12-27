# Boss 1 Tasarımı — Kızıl Ronin Karan (`docs/boss-design.md`)

## Kimlik ve Denge

- **Adı:** Kızıl Ronin — Karan
- **Can:** `1600 HP` (Faz 2 geçişi `800 HP` / `%50` sınırında)
- **Tasarım Felsefesi:** Ağırlıklı olarak okunabilir ve ritmik kılıç saldırıları yapar; oyuncuyu blok ritmini öğrenmeye ve çoklu komboların tamamını bloklayarak ağır çekim karşı saldırı açmaya teşvik eder. Nadir bloklanamayan saldırı, sıçrayıp yer şok dalgası yaratma ve büyümsü ışın saldırılarıyla tüm hareket repertuvarını (Kaçınma, Zıplama, Eğilme) test eder.

## Saldırı Repertuvarı

| Saldırı Adı | Tip | Vuruş | Karşı Hamle | Hazırlık / Ritim Özeti |
| :--- | :--- | :---: | :--- | :--- |
| **Dikey Kesik** | Kılıç | 1 | Sol Dokun (Blok) | Belirgin baş üstü kaldırma (`0.56s`), tek net iniş. |
| **Çifte Çapraz** | Kılıç Kombo | 2 | 2x Blok -> **Ağır Çekim Karşı** | İlk vuruş `0.52s`, ikinci çapraz dönüş `0.42s` sonra. |
| **Üçlü Kasırga** | Kılıç Kombo | 3 | 3x Blok -> **Ağır Çekim Karşı** | `0.54s` -> `0.40s` -> `0.48s` (son vuruş gecikmeli ağır kesik). |
| **Kızıl Deliş** *(Nadir)* | Bloklanamaz `[!]` | 1 | Sol/Sağ Kaydır (Kaçın) | Kırmızı uyarı işareti + karanlık alevle geriye eğilme (`0.68s`), uzun delici hamle. |
| **Gökyüzü Çöküşü** | Sıçrama + Şok Dalga | 1 | Yukarı Kaydır (Uzun Zıpla) | Havaya yüksek sıçrayış (`0.52s`), tepede kısa asılı kalma (`0.22s`), yere sert saplama -> zeminde ilerleyen alev dalgası. |
| **Kızıl Işın** | Büyü Işını | 1 | Aşağı Kaydır (Eğil) | Özel büyü animasyonu: kılıcı yere saplar, göğüs hizasında mor-altın küre ve yatay nişan lazeri (`0.72s`), ardından kalın yatay ışın (`0.46s`). |
| **Dörtlü Kızıl Fırtına** *(Faz 2)* | Kılıç Kombo | 4 | 4x Blok -> **Büyük Ağır Çekim İnfaz** | `0.48s` -> `0.36s` -> `0.36s` -> `0.50s` ritmik 4'lü fırtına. |

## Faz 2 — Kızıl Tutulma (`<= %50 Can`)

- Boss canı `%50` sınırına indiğinde hasar anlık sınırda durur ve `1.25s`'lik dramatik **Kızıl Tutulma** geçişi oynar (boss kılıcını yere vurur, gökyüzü kan kızılına döner, korlar hızlanır).
- Saldırılar arası bekleme süresi `%26` kısalır, **Dörtlü Kızıl Fırtına** açılır ve Gökyüzü Çöküşü veya Kızıl Işın saldırılarının ardından daha hızlı kılıç baskısı uygulanır.

## Yeni Boss Ekleme Rehberi (Uçtan Uca Yol Haritası & Kurallar)

Yeni bir boss eklerken harici bir talimat dosyasına ihtiyaç duymadan aşağıdaki **6 adımlık uçtan uca akışı** ve tasarım standartlarını uygulayın:

### 1. Veri Modeli & Boss Kataloğu
- **`GameModels.kt`:** `BossType` enum'una yeni boss sabitini ekleyin (örn. `THUNDER_SHOGUN`). Gerekirse yeni boss'a özel durum alanlarını (özel faz zamanlayıcıları, ek mermi/klon/silah durumları) `BossState` veya `CombatSnapshot` içine **varsayılan değerli** (mevcut boss'ları etkilemeyecek biçimde) ekleyin.
- **`BossDefinition.kt`:**
  - `BossDefinition` arayüzünü uygulayan yeni bir `object <YeniBoss>Boss` oluşturun (`id`, `bossType`, `title`, `name`, `maxHp`, `totalPhases`, `phase2HpThresholdRatio`, `phase3HpThresholdRatio`, `openingPatternId`, `patterns`).
  - `BossCatalog.all` listesine ve `BossCatalog.byType(...)` dalına ekleyin.
- **Standart Denge & Hasar Kuralları (Kullanıcı farklı istemedikçe):**
  - Normal bloklanabilir silah vuruşları: **`10` hasar**.
  - Ağır / kaçınılmaz (`危` Kanji) / zıplama şok dalgası / ışın saldırıları: **`25` hasar**.
  - Çoklu fırtına / hızlı ultimate vuruşları: **`10–15` hasar**.
  - Tam kombo bloğu: Hasarsız ağır çekim karşı (`SLOWMO_COUNTER`) + **`2.0s`** sersemleme (`BOSS_FULL_PARRY_STAGGER_SEC`).
  - Ultimate / final fırtına sonu: **`10.0s`** serbest vuruş sersemlemesi (`BOSS_ULTIMATE_STAGGER_SEC`).
  - Blok penceresi: **`-150ms / +150ms` (toplam `300ms`)** — yeni boss'ta bozulmamalıdır.
  - Tüm saldırı vuruş süreleri oyunun standart `1.25x` Keskin İvme okunabilirliğine uygun (`windupSec ~ 0.42s–0.64s`, temas noktası belirgin, parıltı çakması senkron) olmalıdır.

### 2. Dövüş Motoru & Özel Mekanikler (`CombatEngine.kt`)
- `boss.bossType` kontrolüyle yalnızca yeni boss'a özgü faz geçişleri, hareket biçimleri (örn. hızlı yatay kayma `slideDashTimer`, sıçrama, menzilli saldırı) ve özel ultimate aşamalarını izole ederek ekleyin; Boss 1 (**Karan**) ve Boss 2 (**Yukina**) davranışlarına dokunmayın.
- Yüksek hızlı yatay/çapraz saldırılarda çarpışma atlamaması (*tunneling*) için **sürekli taramalı aralık kontrolü** (*swept segment check*) kullanın.
- Okunabilirlik kuralı:
  - Bloklanamaz saldırılarda baş üstü **`危` Kanji** (`← →` kaçın) kuralını koruyun.
  - Kenarlardan gelen hızlı saldırılarda ekran içinde görünür kısa bir **gerilme anı (*coil telegraph*, `~0.30–0.40s`)** ekleyin ve aynı anda haksız biçimde üst üste binen saldırılar üretmeyin.
  - Kalabalık/fırtına fazlarında kamera zoom'unu oyuncunun ve saldıranların normal okunabilir boyutunu koruyacak düzeyde (`>= 0.80f`) tutun.

### 3. Prosedürel Ses (`CombatSoundEngine.kt`)
- Harici MP3/WAV eklemek yerine yeni boss'un imza seslerini (örn. elektrik çatırtısı, ağır gürz, ok ıslığı) `SoundBank` içinde `Dispatchers.IO` / arka plan iş parçacığında üretilen 44.1 kHz prosedürel PCM tamponları olarak ekleyin; ana iş parçacığını asla bloklamayın.

### 4. İskelet Pozları & 2D Anime Görsel Katmanı
- **`StickmanRig.kt`:** Yeni boss'un ölçeğini (`scale`), duruşunu, silah uzunluğunu ve özel aksiyon pozlarını ekleyin. Saldırılar arası boyut sıçraması olmaması için tüm normal vuruşlar aynı sabit iskelet ölçeği üzerinden akar.
- **Yeni `<Boss>Renderer.kt` + `ArenaRenderer.kt`:**
  - **Mod A — Görsel Üretebilen Ajanlar (Antigravity vb.):** `docs/animation-rendering.md` içindeki **2D Anime Sanat Yönetimi (Art Bible) & Sprite Üretim Protokolü**'nü izleyerek şeffaf cel-shaded WebP parçalarını (`app/src/main/res/drawable-nodpi/anime_<boss>_*.webp`) üretin, `AnimeSpriteBank.kt` içine nullable alanlar olarak ekleyip `AnimeBoneDrawer.kt` ile giydirin. Yükleme öncesi/eksik asset için prosedürel fallback çizimini de mutlaka yazın.
  - **Mod B — Yalnızca Kod Üreten Ortamlar (Google AI Studio vb.):** `AnimeSpriteBank.kt` içinde yeni boss için opsiyonel (nullable) alanları veya fallback yapısını koruyup, doğrudan `CharacterRenderer` / `KunoichiRenderer` kalitesinde katmanlı **2D anime-cel prosedürel Canvas** çizimi yazın (kalın mürekkep dış hat + 2-ton düz cel gölge + altın rim-light + `drawFlowingRibbon` pelerin/kuşak fiziği). Böylece boss AI Studio içinde anında derlenip oynanabilir olur; ileride Antigravity ile WebP parçaları eklendiğinde mevcut kanca üzerinden otomatik anime sprite görünümüne geçer.
- **Kural:** Saldırı sırasında boyut değiştiren tam-boy keyframe veya istenmeyen ateş/alev efekti eklemeyin.

### 5. Arayüz & Boss Seçici (`CombatScreen.kt`)
- Ana menüdeki Boss seçici satırına yeni boss kartını (renk vurgusu, faz sayısı, kısa kimlik etiketi) ekleyin.
- Önceki boss'un zafer ekranındaki **"SONRAKİ BOSS"** butonunu yeni boss'a bağlayın.
- Yeni boss'un 3+ fazı veya özel ultimate sayacı varsa can barı faz çentiklerini ve üst/yan HUD göstergesini ekleyin.

### 6. Zorunlu Test, Derleme ve Dokümantasyon Kontrolü
- **`CombatEngineTest.kt`:** Yeni boss için en az şu birim testlerini ekleyin:
  - Katalogdan yüklenme ve temel kılıç kombosu bloklama (`±150ms`),
  - Faz geçişi ve HP eşik kilidi,
  - Özel mekanik / ultimate akışı ve bitiminde sersemleme.
- **`./gradlew :app:testDebugUnitTest assembleDebug`** çalıştırıp tüm testlerin `%100` geçtiğini doğrulayın.
- **AI Studio uyumluluk kontrolü:** Yeni `.java`, XML layout, C/C++, ekstra modül yok; `app/build.gradle.kts` (`signingConfigs`), `settings.gradle.kts`, `metadata.json` dokunulmamış; `tmp_art_refs/`, `debug.keystore` ve `my-upload-key.jks` temizlenmiş olmalı.
- **`agent.md`, `docs/boss-design.md` ve `docs/animation-rendering.md`** dosyalarına yeni sürüm özetini kaydedin.

---

## Ayrıntılı Değişiklik ve Hata Kayıtları

- **v1.0**: Boss 1 (**Kızıl Ronin Karan**) 2 fazlı saldırı tablosu, özel büyü ışını ve sıçrama şok dalgası akışıyla oluşturuldu.
- **v1.3 (Yüksek Saldırı Sıklığı, Numara Sayacı `1/3` & Faz 2 Ölüme Yakın 99 Vuruş Kıyameti):**
  - *Artırılmış Saldırı Sıklığı:* Saldırılar arası bekleme süresi ciddi biçimde kısaltıldı (Faz 1: `0.28s–0.42s`, Faz 2: `0.16s–0.28s`) ve kombo toparlanma süreleri `%32` hızlandırıldı; Boss artık sürekli baskı kurar.
  - *Sayısal Kombo Göstergesi (`1/3`, `2/3`, `3/3`):* Boss kılıç kombosuna girdiğinde hem Boss can barı altında hem üst-ortada mevcut vuruş / toplam vuruş numarası net biçimde gösterilir.
  - *Ölüme Yakın 99 Vuruş Fırtınası (`BossAction.FRENZY_99`):* Faz 2'de Boss canı `%22` (`<= 352 HP`) altına indiğinde tek seferlik dramatik kıyamet başlar (`1.35s` titreyen giriş + korkunç tipografiyle `99 VURUŞ` ilanı). Vuruşlar `0.46s` yavaş ritimle başlayıp `0.105s` parmak spam hızına kadar kademeli hızlanır (`CombatEngine.frenzyStrikeDuration`). 99 vuruş tamamlandığında kahraman otomatik ağır çekim infaz darbesiyle (`460 HP`) savaşı bitirir; ayrıca ses motoru çoklu iş parçacığı havuzuna (6 thread) yükseltilerek saniyede 9-10 çınlama sesinin kesintisiz çalması sağlandı.
- **v1.4 (Yukarıdan Ağırlıklı Kılıç Varyasyonları, Ara Sıra Saplama, Nadir Alttan Kesik & 35–40. Vuruşta Spam Hızı):**
  - *Yeni Saldırı Stilleri:* `SwordSwingStyle.HIGH_ARC_CLEAVE` (yüksek geniş yaylı baş üstü darbe) ve `SwordSwingStyle.QUICK_THRUST` (bloklanabilir hızlı ileri saplama) eklendi.
  - *Yukarı Ağırlıklı Dağılım (`CrimsonRoninBoss.patterns`):* Kılıç kombolarının büyük bölümü yukarıdan gelen farklı açılarla (`OVERHEAD_CHOP`, `DIAGONAL_DOWN`, `HIGH_ARC_CLEAVE`, `HEAVY_FINISHER`) kurulur; ara sıra bloklanabilir ileri saplama (`ID_OVERHEAD_THRUST` ve `ID_QUAD_STORM` 3. vuruş) karıştırılır, alttan kesik (`REVERSE_UP`) ise yalnızca düşük ağırlıklı (`0.85f`) `ID_LOW_MIXUP_TRIPLE` ile nadiren gelir.
  - *99 Vuruş Ritim & Çeşitlilik:* 99 vuruşluk fırtına da 8 vuruşluk yukarı ağırlıklı + saplama + nadir alttan döngü kullanır ve 35–40. vuruşlarda tam parmak spam temposuna ulaşır. `1/3` vuruş göstergesi artık doğrudan Boss'un üstündeki küçük kutuda yer alır (99 vuruş korku tipografisi aynen korunur).
- **v1.5 (Sık ve Zincirli Sıçramalar, Daha Sık ve Uzun Kızıl Işınlar & Daha Ağır Önlenemez Saldırı):**
  - *Sıçrama ve Işın Ağırlıkları (`CrimsonRoninBoss`):* `ID_SKY_LEAP_SLAM` ve `ID_ARCANE_BEAM` seçim ağırlıkları `weightPhase1 = 2.45f`, `weightPhase2 = 2.95f` değerine yükseltildi.
  - *Üst Üste Zincirli Sıçramalar (`skyLeapRemainingChain` / `skyLeapTotalChain`):* `SKY_LEAP_SLAM` başlatıldığında Faz 1'de `%45` ihtimalle 2'li, Faz 2'de `%40` 2'li / `%22` 3'lü ardışık sıçrama zinciri seçilir; her iniş sonrası şok dalgası yayıp kısa bir yaylanma (`0.32s` / `0.26s`) ile yeniden havalanır.
  - *Uzun Süreli Kızıl Işın (`beamFireDuration` / `beamExtended`):* `ARCANE_BEAM` Faz 1'de `%48`, Faz 2'de `%62` ihtimalle uzatılmış ışın olarak (`1.18s` / `1.32s`, standart `0.68s`) ateşlenir ve özel `CombatSoundEvent.BeamFireLong` sesi çalar.
  - *Daha Ağır Önlenemez Saldırı (`UNBLOCKABLE_THRUST`):* Hazırlık süresi Faz 1'de `0.90s`, Faz 2'de `0.78s`, atılım `0.32s` (`860f` hız, `28` hasar, `0.80s` toparlanma) olarak ağırlaştırıldı; `StickmanRig` geç gerinmede gerilim titremesi ekler ve üst-ortada ürkütücü `ÖNLENEMEZ` uyarısı (`UnblockableDreadBanner`) belirir.
- **v1.6 (Daha Az Bekleyen Agresif Boss, Çok Sık Zıplama/Işın & İki Elli Baş Üstü `Kızıl İnfaz`):**
  - *Kısaltılmış Saldırı Araları & Hızlı Takip:* Tüm kılıç kombolarının `recoverySec` değerleri (`0.30–0.38s`) ve `finishBossPattern` bekleme süreleri (`0.05–0.14s` + `0.06s` sapma) belirgin biçimde kısaltıldı; Boss saldırı aralarında daha hızlı ilerleyip (`325f / 390f`) aralıksız baskı kurar.
  - *Çok Daha Sık Zıplama & Işın:* `ID_SKY_LEAP_SLAM` ve `ID_ARCANE_BEAM` ağırlıkları `weightPhase1 = 3.45f`, `weightPhase2 = 4.05f` düzeyine çıkarıldı; başlangıç kombosu sonrası zorunlu 2. kılıç kilidi kaldırılarak Zıplama ve Işın erken devreye girebilir hâle getirildi. Zincirli zıplama ihtimali Faz 1'de `%56` (2x), Faz 2'de `%44` (2x) + `%28` (3x), uzatılmış ışın ihtimali Faz 1'de `%56`, Faz 2'de `%68` olarak yükseltildi.
  - *Kızıl İnfaz (Düz Baş Üstü Kaçınılmaz Darbe):* `ID_UNBLOCKABLE_THRUST` saldırısı saplama yerine **Kızıl İnfaz** adlı iki elli düz baş üstü giyotin darbesine dönüştürüldü (`0.90s / 0.78s` gerinme + `0.30s` Keskin İvme dikey iniş, `30` hasar). Blok, zıplama veya eğilmeyle engellenemez; yalnızca sol/sağ kaçınmayla kurtulunabilir.
- **v1.7 (Kesin Hasar Tablosu `10 / 25 / 20` & Sıklaştırılmış Kaçınılmaz Ağır Vuruşlar):**
  - *Boss 1 Kesin Hasar Değerleri:* Tüm normal kılıç kombosu vuruşları (`CrimsonRoninBoss.patterns`) tam **`10` hasar**; **Kızıl Işın** (`ARCANE_BEAM`), **Gökyüzü Çöküşü** (iniş + şok dalgası) ve **Kızıl İnfaz** (kaçınılmaz baş üstü ağır saldırı) tam **`25` hasar**; korkunç **99 Vuruş** fırtınasındaki her bloklanmayan hızlı vuruş tam **`20` hasar** verir.
  - *Daha Sık Kaçınılmaz Ağır Saldırı:* `ID_UNBLOCKABLE_THRUST` seçim ağırlıkları `weightPhase1 = 3.15f`, `weightPhase2 = 3.75f` düzeyine çıkarıldı ve ardışık tekrar cezası `0.12f`'den `0.30f`'ye yumuşatıldı.
- **v1.8 (Boss 2: Beyaz Gölge Yukina — 3 Fazlı Kunoichi & Ultimate Sonrası `10.0s` Sersemleme):**
  - *Boss 1 — 99 Vuruş Sonrası 10sn Sersemleme:* `FRENZY_99` tamamlandığında Boss 1 artık otomatik infazla ölmek yerine **`10.0` saniye** (`BOSS_ULTIMATE_STAGGER_SEC = 10.0f`) sersemler (`BossAction.STAGGERED`) ve kahramanın serbestçe saldırmasına izin verir.
  - *Boss 2 (`WhiteShadowKunoichiBoss` — `BEYAZ GÖLGE — YUKİNA`, `1800 HP`, 3 Faz):*
    - **Görsel Kimlik:** Beyaz ipek kunoichi kıyafeti, belinde canlı kırmızı `obi` kuşağı ve savrulan kırmızı kuşak uçları, siyah yüksek at kuyruğu, gümüş-beyaz `ninjato` kılıcı (`KunoichiRenderer`).
    - **Faz 1 (`%100 -> %66 HP`):** Çevik tekli ninja düellosu (hızlı 1–4 vuruşlu ninjato komboları, baş üstü `危` Kanji kaçınılmaz darbesi, gölge sıçrama şok dalgası).
    - **Faz 2 — İkiz Gölge (`%66 -> %33 HP`):** Yukina kendini kopyalayarak 2 bedene ayrılır (`TwinCloneState`); biri oyuncunun sağında, biri solunda aynı anda konumlanıp koordineli veya üst üste binen saldırılar yapar. Kahraman manuel yön çevirmeden otomatik olarak saldıran tarafa dönerek bloklar ve her vuruş zamanında bloklandığı sürece `10ms` arayla bile beklemesiz ardışık blok zincirleyebilir; erken/zamansız basışta standart `PARRY_WHIFF` (`0.24s`) cezası aynen işler.
    - **Faz 3 — Yüz Gölge Fırtınası (`<= %33 HP`, `BossAction.CLONE_STORM_100`):** Yukina kendini 100 bedene böler, kamera geniş panoramik açıya (`zoom = 0.50f`, arena `±720f`) uzaklaşır ve sağdan, soldan, üst-çaprazlardan ve tam tepeden asenkron **100 uçan tekme** (`FlyingKickClone`) saldırısı başlar. Oyuncu kırmızı-beyaz yörünge çizgilerini okuyarak sağa/sola serice kaydırarak kaçınır. 100 uçan tekmenin tamamı bittiğinde Yukina yere inip **`10.0` saniye** sersemler (`BOSS_ULTIMATE_STAGGER_SEC = 10.0f`) ve serbest vuruş penceresi açar.
- **v1.9 (Yukina Sabit `1.25x` Tüm Maç Hızı, Faz 2 Yalnızca Yukarıdan Kılıç Saldırıları & Faz 3 Tek Tek Çok Hızlı 100-Klon Çok Seviyeli Tekme Fırtınası):**
  - *Tüm Maç Sabit `1.25x` Saldırı Hızı:* `WhiteShadowKunoichiBoss` temel kılıç vuruş süreleri standart `1.25x` temposuna (`0.54s–0.64s` ilk darbe, `0.46s–0.54s` zincir) hizalandı ve `CombatEngine` / `StickmanRig` içinde Yukina ile İkiz Klonunun faz kaynaklı (`0.90f`) hızlanması kapatılarak tüm maç boyunca tam `1.25x` sabit tutuldu.
  - *Faz 2 Yalnızca Yukarıdan Saldırılar:* Faz 2'de eski saplama, alttan kesik, kaçınılmaz veya sıçrama desenlerinin `weightPhase2` değerleri `0f` yapıldı; yalnızca yukarıdan gelen `OVERHEAD_CHOP`, `DIAGONAL_DOWN`, `HIGH_ARC_CLEAVE` ve `HEAVY_FINISHER` kullanan `ID_PHASE2_OVERHEAD_TRIPLE`, `ID_PHASE2_OVERHEAD_QUAD` ile aynı havuzu kullanan `pickPhase2OverheadStyle()` (İkiz Klon) aktiftir.
  - *Faz 3 — Tek Tek, Çok Hızlı & 3 Yükseklikli 100 Tekme (`CLONE_STORM_SLOTS`, `FlyingKickType`):* 100 klonun tamamı arenayı çevreleyen katı bir amfitiyatroda konumlanır ve sırayla **tek tek (`active.isEmpty()`)** çok hızlı biçimde (`telegraphDur` `0.27s -> 0.16s`, `diveDur` `0.21s -> 0.15s`, aralık `0.025s`) saldırıya fırlar. 100 tekmenin deterministik dağılımı: **64 `OVERHEAD_DIVE`** (yukarıdan dalış — `←/→` kaçın), **18 `SIDE_HIGH_KICK`** (yan-üst yatay uçan tekme — `↓` eğil) ve **18 `SIDE_LOW_SWEEP`** (yan-alt zemin kayma süpürmesi — `↑` zıpla). 100 tekme bittiğinde Yukina yere inip `10.0s` sersemler.
- **v1.10 (Yukina Faz 2 Sıralı `8/8` Müzikal Ritim — Sıfır Çakışma):**
  - *Eşit Çeyrek Vuruş & Tam Yarım-Vuruş Senkronu:* `ID_SILK_TWIN_SLASH`, `ID_PHASE2_OVERHEAD_TRIPLE` ve `ID_PHASE2_OVERHEAD_QUAD` desenlerindeki tüm vuruşlar `windupSec = 0.50f / activeSec = 0.135f` (`1.25x` sabit hızda tam `0.517s` vuruş döngüsü) olarak eşitlendi. `scheduleCoordinatedCloneStrike` İkiz Klonu tam yarım vuruş gecikmeyle (`halfBeatDelay = beatCycleSec * 0.5f ≈ 0.258s`) ve birebir aynı vuruş temposuyla başlatır; böylece gerçek Yukina `1, 3, 5, 7`, İkiz Klon ise `2, 4, 6, 8` sekizlik notalarında (`8/8` ölçüsü gibi) sırayla **Gerçek → Klon → Gerçek → Klon** vurur.
  - *Bağımsız Klon Saldırısının Kaldırılması & Çakışma Kilidi:* `updateTwinClone` içindeki rastgele bağımsız saldırı zamanlayıcısı kaldırıldı ve `updateBoss` içine `twinClone?.attacking == true` bekleme kilidi eklendi; böylece iki beden asla aynı anda veya birbirine yapışık vurmaz.
- **v1.11 (Faz 1 Sürekli Sağ↔Sol Taraf Değiştirme, `2.35s` Sinematik Faz 2 Klonlama, Azaltılmış Faz 2 Saldırı Miktarı & Daha Rahat Faz 3 Yan Tekmeler):**
  - *Faz 1 Sürekli Sağ↔Sol Ninja Taraf Değişimi (`performKunoichiPhase1SideSwitch`):* Yukina Faz 1'de her yeni saldırı başlangıcında ve çoklu kılıç kombosunun vuruşları arasında ninja dumanı + beyaz-kızıl hız iziyle oyuncunun karşı tarafına (sağ ↔ sol) atılarak saldırır; kahramanın otomatik yön çeviren blok sistemiyle kusursuz uyumludur.
  - *Uzatılmış Sinematik Faz 2 Klonlama Geçişi (`KUNOICHI_PHASE2_SPLIT_SEC = 2.35f`):* Eski `1.15s` anlık geçiş yerine 3 aşamalı (`0.00–0.34` *kuji-in* el mührü + `1.12f` yakınlaşma; `0.34–0.78` patlamalı çift şok dalgası + tek bedenden (`splitOriginX`) zıt kavisli uçuşla ikiye ayrılış + `0.84f` geniş çerçeve; `0.78–1.00` aynalı iniş ve kılıç gardı parlaması) `2.35s` klonlama ritüeli eklendi.
  - *Azaltılmış Faz 2 Saldırı Miktarı (Aynı Sabit `1.25x` Hız & `8/8` Ritim):* `ID_PHASE2_OVERHEAD_QUAD` (`4+4`) Faz 2 havuzundan çıkarıldı (`weightPhase2 = 0f`), `ID_SILK_TWIN_SLASH` (`2+2 = 4` vuruş, `weightPhase2 = 4.2f`) ana desen ve `ID_PHASE2_OVERHEAD_TRIPLE` (`3+3 = 6` vuruş, `weightPhase2 = 1.4f`) ikincil desen oldu; Faz 2 kombo sonrası nefes bekleme süresi `0.62s`'ye çıkarıldı.
  - *Faz 3 Yan-Üst & Yan-Alt Tekmelerde Daha Rahat Tepki Penceresi:* Yukarıdan dalışlar (`OVERHEAD_DIVE`) hızlı temposunu korurken, yan-üst (`SIDE_HIGH_KICK`) ve yan-alt (`SIDE_LOW_SWEEP`) tekmeler bir tık yavaşlatıldı (`telegraphDur = 0.37s -> 0.30s`, `diveDur = 0.32s -> 0.26s`).
- **v1.12 (Faz 2 Asenkron Kombinasyonlar + Artırılmış Saldırı Miktarı, Çok Hızlı Eğilmesiz 100-Beden Zıplama/Koşu Fırtınası & Kesin Hasar Tablosu):**
  - *Faz 2 Asenkron Saldırılar & Artırılmış Hacim (`scheduleCoordinatedCloneStrike`, `WhiteShadowKunoichiBoss`):* Faz 2 artık `8/8` sıralı ritmi (`0.50` gecikme) iki yeni asenkron modla harmanlar: hızlı erken senkop (`0.24` gecikme + kaydırılmış `0.45s` klon ritmi) ve gecikmeli ek vuruşlu yankı (`0.72` gecikme + `0.55s` ritim + `+1` sürpriz vuruş). `ID_PHASE2_OVERHEAD_TRIPLE` (`3.2f`) ve `ID_PHASE2_OVERHEAD_QUAD` (`1.6f`) yeniden güçlendirilip kombo arası nefes süresi `0.38s`'ye çekildi (tüm saldırılar sabit `1.25x` ve yalnızca yukarıdan).
  - *Faz 3 — 100 Beden Fırtınası (Yalnızca Sağ/Sol + Zıplama, Eğilme Yok, Çok Daha Hızlı):* `SIDE_HIGH_KICK` tamamen kaldırıldı; 100 beden artık **64 yukarıdan takip edilebilir zıplama** (`telegraph 0.13s->0.085s`, `dive 0.21s->0.165s`, `←/→` kaçın) ve **36 kenarlardan zeminde koşarak saldırı** (`y = 0f`, `telegraph 0.14s->0.095s`, `dive 0.22s->0.155s`, `↑` zıpla) olarak ölü boşluksuz (`cloneSpawnTimer = 0.0f`) çok daha hızlı akar.
  - *Kesin Hasar Tablosu:* **Yukina** normal kılıç saldırıları **`10`**, ağır saldırılar (`UNBLOCKABLE_THRUST`, `SKY_LEAP_SLAM` / şok dalgası) **`25`**, 100-beden fırtınası (hem yukarıdan hem yandan koşanlar) **`10`** hasar; **Boss 1 (Kızıl Ronin Karan)** 99-vuruş fırtınası her vuruşta **`15`** hasar verir.
- **v1.13 (Yukina Faz 2 Çoğunlukla `8/8` + Nadir Asenkron & Bir Tık Azaltılmış Saldırı Sıklığı):**
  - *%80 Sıralı `8/8`, %20 Nadir Asenkron (`scheduleCoordinatedCloneStrike`):* Faz 2 İkiz Klon zamanlayıcısı `exchangeIdx % 5` döngüsüne alındı; her 5 kombo değişiminin 4'ü (`%80`) temiz yarım vuruşluk **`8/8` sekizlik ritim** (`beatCycleSec * 0.50f`) kullanırken yalnızca 5. değişim (`%20`, dönüşümlü erken senkop veya gecikmeli yankı) asenkron gelir.
  - *Bir Tık Azaltılmış Saldırı Sıklığı:* Faz 2 kombo sonrası dinlenme süresi `0.38s -> 0.56s` olarak uzatıldı; desen ağırlıkları `ID_SILK_TWIN_SLASH = 3.2f`, `ID_PHASE2_OVERHEAD_TRIPLE = 2.4f`, `ID_PHASE2_OVERHEAD_QUAD = 1.0f` ve toparlanma süreleri `0.36s / 0.38s / 0.40s` şeklinde hafifçe yumuşatıldı (sabit `1.25x` saldırı hızı ve yalnızca yukarıdan kesik kuralı korunur).
- **v1.16 (Yukina Faz 1 Hızlı Yatay Kayış & Faz 3 Yakın/Normal Boyutlu 100-Beden Fırtınası):**
  - *Faz 1 Hızlı Yatay Kayış (`slideDashTimer = 0.135s`):* Anlık ışınlanma yerine Yukina kendi modeliyle zeminde sağa/sola hızla kayıp hemen ardından saldırıya başlar.
  - *Faz 3 Yakın Kamera (`zoom = 0.86f`) & Okunaklı 100-Beden Akışı:* Bekleyen 100 beden ekranı dolduracak yakınlıkta dizilir, saldıran bedenler hem yukarıdan hem yandan normal savaş boyutunda görünür. Yandan saldırılar her zaman tek beden gelir ve kenarda görünür gerilme anı (`0.32–0.40s`) gösterir; yukarıdan düşüşler daha takip edilebilir hızdadır (`0.30–0.36s`) ve bazen `1`, bazen aralarında kaçış boşluğu bırakarak aynı anda `2` beden birden düşer.
- **v1.17 (3 Fazlı Karan & %18 Düşük Can Faz 3, Sık/Hızlı Ağır Saldırılar, Yukina Faz 1 Arkaya Geçiş Fix & Faz 3 Yavaş Yukarı / Sık Sağ-Sol Koşu):**
  - *Her İki Boss'ta 3 Faz & Düşük Canlı Final Fazı:* Boss 1 (**Karan**) `totalPhases = 3` (`%56` Faz II, `%18` Faz III — 99 Vuruş Kıyameti), Boss 2 (**Yukina**) `totalPhases = 3` (`%60` Faz II, `%18` Faz III — 100 Beden Fırtınası) olarak eşit üçüncü parça yerine canları gerçekten azaldığında final fazına geçer.
  - *Daha Sık & Bir Tık Daha Hızlı Ağır Saldırılar:* `ID_UNBLOCKABLE_THRUST` (`4.20 / 4.85`), `ID_SKY_LEAP_SLAM` / `ID_ARCANE_BEAM` (`4.45 / 5.10`) ve Yukina `ID_KUNOICHI_UNBLOCKABLE` (`3.60`) / `ID_KUNOICHI_MOON_LEAP` (`3.20`) ağırlıkları artırıldı; hazırlık süreleri (`unblockableWindupSec = 0.76s / 0.66s`, `UNBLOCKABLE_LUNGE_DUR_SEC = 0.25s`, `beamChargeDurSec = 0.60s / 0.52s`, `SKY_LEAP_SLAM` `0.15/0.32/0.17/0.13s`, şok dalgası `620/700`) hızlandırıldı.
  - *Yukina Faz 1 Arkaya Geçiş & Faz 3 Dengesi:* `performKunoichiPhase1SideSwitch` artık `player.x`'i asla değiştirmez ve `enforceArenaBoundsAndSeparation` içinde `slideDashTimer > 0f` hariç tutularak Yukina oyuncuyu kaydırmadan doğrudan arkasına geçer. Faz 3'te yukarıdan düşüşler daha yavaş (`0.46–0.54s`, tam beden boyutunda kaçınma gerektirir), yan koşular çok daha sık (`52/100`, sağ-sol dönüşümlü koşu animasyonu + hafif koşu dumanı) olacak şekilde yeniden dengelendi.




