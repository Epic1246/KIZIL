# Kızıl Kılıç — Kök Ajan Rehberi (`agent.md`)

**Kızıl Kılıç** (2D Anime Hibrit — Boss Rush Aksiyon Oyunu) için kısa ve yüksek öncelikli kök kurallar rehberidir.

> **Bağlam Kuralı:** `docs/` altındaki dosyalara **yalnızca ilgili alt sistemde değişiklik yaparken gerçekten gerektiğinde** bakın. Tüm dokümanları peşin okuyup bağlamı şişirmeyin; en kritik kurallar ve güncel temel değerler zaten aşağıdadır.

## İhtiyaç Hâlinde Bakılacak Dokümanlar (`docs/`)

| Değişiklik Alanı | Yalnızca Gerektiğinde Oku |
| :--- | :--- |
| Ekran/paket yapısı, oyun döngüsü, ses motoru | `docs/architecture.md` |
| Blok penceresi, kombo/stagger, hasar, stun | `docs/combat-mechanics.md` |
| 2D Anime sprite/iskelet, Art Bible, kamera, VFX | `docs/animation-rendering.md` |
| Mevcut Boss'lar (**Karan**, **Yukina**) veya yeni Boss ekleme | `docs/boss-design.md` |
| Dokunma/kaydırma eşikleri ve giriş sistemi | `docs/controls-input.md` |
| GitHub Actions CI, APK imzalama, `versionCode` | `docs/ci-build-signing.md` |
| Kronolojik sürüm geçmişi (v1.0 → güncel) | `docs/changelogs.md` *(sadece geçmiş kontrolü gerekirse)* |

## Sert Kırmızı Çizgiler (AI Studio Build & Kalite)

1. **AI Studio Platform Sınırları:**
   - Yalnızca **saf Kotlin + Jetpack Compose (`Canvas`)** kullanın.
   - **EKLEMEYİN:** `.java` dosyası, XML layout (`res/layout/*.xml`), C/C++ veya NDK (`.so` / CMake), ekstra Gradle modülü, ikinci `Activity` veya Unity/Godot/libGDX/Spine runtime.
   - `app/build.gradle.kts` içindeki `signingConfigs`, `settings.gradle.kts` ve kök `metadata.json` dosyalarına **dokunmayın**.
2. **Başlangıç Performansı & Asset Sınırı:**
   - Tüm bitmap/WebP yüklemeleri **`Dispatchers.IO`** (`AnimeSpriteBank.loadFromResources`) üzerinde asenkron, her görsel alan **nullable** ve prosedürel Canvas fallback'li olmalıdır.
   - `app/src/main/res/drawable-nodpi/` `< 15 MB` tutulmalı; geçici dosyalar (`tmp_art_refs/`, `debug.keystore`) teslim öncesi mutlaka silinmelidir.
3. **Görsel Tutarlılık:**
   - Saldırı vuruşları arasında **boyut sıçraması** olmamalıdır (saldırıda ölçek değiştiren tam-boy keyframe veya gereksiz alev/ateş efektleri eklemeyin).
   - Çoklu klon sahnelerinde 60 FPS için arka plan figürleri hafif çizimle, aktif saldıranlar tam savaş boyutunda ve okunaklı gerilme (*telegraph*) ipuçlarıyla çizilmelidir.

## Güncel Temel Değerler & Oynanış Değişmezleri

Kullanıcı açıkça istemedikçe aşağıdaki güncel dengeyi bozmayın:

- **Blok & Sersemleme:** `-150ms / +120ms` (`270ms` toplam — `150ms` erken + `120ms` geç tampon), her blokta `+5 HP`. Spam bloku engellemek için **`340ms`** tekrar kullanamama bekleme süresi (`PARRY_SPAM_COOLDOWN_SEC = 0.34f`) vardır; ancak düşman saldırısı aktif olarak zamanında blok penceresine giriyorsa (`isTimelyIncomingEnemyAttack`) bu süre yok sayılır. Tam kombo bloğu → hasarsız `SLOWMO_COUNTER` + **`1.25s`** Boss sersemlemesi (`BOSS_FULL_PARRY_STAGGER_SEC = 1.25f`). 99-Vuruş / 100-Beden ultimate sonu → **`10.0s`** sersemleme. Başarılı blokta tam ekran flaş / B&W *impact frame* efekti **yoktur** (yalnızca temas noktasında kısa kılıç ışık parlaması).
- **Kahraman & Ağır Darbe Stunu:** `2.50x` saldırı hızı (`scale = 1.0f`, iki elli kabza tutuşu hizalı), blok her zaman saldırıyı iptal eder (saldırı bloku bozamaz); saldırı öncesi savurma sesi yoktur (yalnızca çınlamalar/darbeler) ve hem kahraman hem düşman zıplamasında yeni rüzgâr efektli `sfx_jump.m4a` çalar. Tüm bosslarda **kılıç saldırıları öncelikli (~%59–60)**, ağır saldırılar (`25` hasar: `UNBLOCKABLE_THRUST`, `SKY_LEAP_SLAM`/şok dalgası, `ARCANE_BEAM`) aktif ikinci plandadır (~%40–41); oyuncu sola/sağa kaçındığında boss **mıknatıs gibi yapışmadan olduğu yerde kalır** ve ağır darbe isabet ederse kahramanı yere düşüp hızlıca kalkan **`PlayerAction.KNOCKDOWN_STUN`** (`0.84s`) durumuna sokar.
- **Boss 1 — Kızıl Ronin Karan (`scale = 1.18f`, 3 Faz):** `%56` Faz II, **`%18`** Faz III (**99 Vuruş** fırtınası; korkunç tipografi sol üst / sağ üst tepede **dev `114.sp`**, her bloklanmayan vuruş **`20`** hasar, 35–40. vuruşlara kadar blok gerektiren ivmeli artış + ~50. vuruşta parmak spam temposu). Normal kılıç `10`, ağır saldırılar `25` hasar; **Arcane Beam** her zaman uzun sürer (`1.32s`/`1.44s`, basılı eğilme `crouchHeld` gerektirir) ve oyuncu zıplarsa havada otomatik aim alarak isabet eder (yalnızca eğilerek kaçınılır).
- **Boss 2 — Beyaz Gölge Yukina (`scale = 1.0f`, `YUKINA_SWORD_LEN = 88f` — dengeli kafa `51f`, dolgun gövde `1.24x` & kol `0.82/0.74x`, 3 Faz, sabit `1.00x`):** `%60` Faz II (**İkiz Klon**, `%80` sıralı `8/8` + `%20` nadir asenkron, **sürekli yukarıdan (`OVERHEAD_CHOP`/`HIGH_ARC_CLEAVE`)** saldırılar, **yalnızca Yukina Faz 2'ye özel** sol/sağ kaçınmada kahraman hareket yönüne döner), **`%18`** Faz III (**100 Beden**: `0.56x` panoramik zoom-out, `1→100` teker teker çoğalma, **`60` adet 5'erli/6'şarlı dik yukarıdan aşağıya** iniş — aynı düşüş hızıyla `0.54s→0.44s` daha kısa dalga arası bekleme `0.44s→0.34s` + `0s` dalga aralığı + yalnızca yerde kırmızı uyarı ışığı `←/→` ve sadece `5` hasar, `40` adet yan koşu `5` hasar + **`KNOCKDOWN_STUN`**).
- **Boss 3 — Zihin Okuyan Yomi (`scale = 1.05f`, 2 Faz):** Siyah giyimli, tam maskeli, başlangıçta özel düşünme animasyonu (`MIND_INTRO_THINK`). Giriş okuma: sağ/sol kayış, zıplama, eğilme ve saldırı blokunu birebir taklit eder; oyuncu saldırmadığında sessizce bekler. **ms gecikmenin birikmesi için düz saldırı dışındaki herhangi bir hareket (zıplama, eğilme, ileri/geri kayma — `hasMixupBeforeLag`) gerekir**; tek başına düz saldırı spamı ms biriktirmez. **Her zaman tek isabette (`1` vuruş)** normalden yüksek hasar (`4.40x`) alır, yere yığılmalı **`MIND_KNOCKDOWN_STUN`** (`0.84s`) yer ve kalkar kalkmaz **`"SALDIRI KOPYALANDI!"`** uyarısıyla (`MIND_REPLAY_INTRO`) oyuncunun yaptığı tüm hareketleri (zıplama, eğilme, ileri/geri kayma ve saldırılar) **kahramanın birebir aynı hızıyla (`2.50x`)** geri oynatır (`MIND_REPLAY_EXECUTE`); kopyalanan kılıç vuruşları oyuncu sağ/sol kaçınsa bile anında mıknatısla yanına ışınlanır ve yalnızca **`%40`** kaçınma şansı (`MIND_REPLAY_DODGE_SUCCESS_CHANCE`) tanıyıp geri kalan `%60`'ta bloku şart koşar. Canı `<= %22` kaldığında yere düşme stunu sonrası **Zihin Kontrolü** (`MIND_CONTROL_INTRO`) başlar ve tüm 6 kontrol her seferinde rastgele değişir; **yalnızca son faza özel** dolan kılıç ve hareket ms kovaları boşalmadan önce çok daha uzun süre (`2.60s` bekleme + `0.28x` yavaş düşüş) yüklü kalır.
- **Boss 4 — Gök Meleği Seraf (`scale = 1.08f`, 3 Eşit Faz — `1800 HP`):** Beyaz-altın kanatlı melek (`AngelRenderer` + 8 şeffaf WebP + `anime_bg_angel_ground.webp` / `anime_bg_clouds.webp`; ayrıca Yukina mevcut Torii arka planını korurken Boss 1 `anime_bg_ronin.webp` ve Boss 3 `anime_bg_mind_reader.webp` gündüz arka planlarını kullanır). **3 fazın can payı eşittir** (`%66.7` Faz II, `%33.3` Faz III). Kılıç saldırı hızı Boss 1 Faz 1 ile aynıdır ama tek seferde **6–7 vuruş** yapar; ışın kılıcı tarzı kılıç sesi (`sfx_angel_sword_cue.m4a`) `WINDUP` başında erken çalar, eğilmeli uçuş sesi (`sfx_angel_flight_cue.m4a`, `0.62s`) uzun/belirgindir ve uçuş öncesi gerilme (`0.78s` yer / `0.74s` bulut) uzundur. Faz 2'de ağır çekimle **tam görünmez** olur (saldırırken sıfır görsel efekt/halka/gölge — yalnızca çarpışma ışığı; sadece saldırı dışındayken ve uzaktayken çok nadiren hafif belirip kaybolur) ve görünmezken eğilmeli uçuş saldırıları da yapar. Faz 3'te bulutlara yükselir, kamera **`0.48x`** uzağa zoom-out yapar, kahramanın ayakları uçuş pozuna geçer, **görünür** yatay/dikey uçuş saldırılarından dik eksenle (yatay→yukarı/aşağı, dikey→sağ/sol) kaçılır, havada saldırılar bazen mıknatısla otomatik hedeflenir, görünmez hava kılıçları ağır çekimsiz gelir ve can `<= 160` olunca yere çakılıp **`10.0s`** sersemler.
- **Boss 5 (Son Boss) — Kozmik Varlık Astralis (`scale = 1.16f`, 5 Faz — `2500 HP`, `%80/%60/%40/%20`):** Alien X esintili yıldızlı galaktik uzaylı (`CosmicRenderer` + 7 şeffaf WebP + aydınlık astral arka plan `anime_bg_cosmic.webp`). **Faz 1:** Melek hızında **10 kombolu** dev galaksi kılıcı atakları. **Faz 2:** Çok hızlı (**`0.75`** süre çarpanı) **10 kombolu** dev galaksi kılıcı atakları. **Faz 3:** Devasa büyür (`3.15x`, kamera **`0.44x`** zoom-out), şok dalgası **olmadan** sürekli zıplayıp ezmeye çalışır (`COSMIC_GIANT_STOMP`) ve nadiren (4–5 zıplamada bir) yerde soluklandığında (`COSMIC_GIANT_BREATHER`) saldırıya açılır. **Faz 4:** Daha da uzağa zoom-out (**`0.34x`**) ile her seferinde **rastgele üretilen** çözülebilir **kızıl çubuk labirenti** (`CosmicMazeGenerator`); soldaki ölümcül ışın sabit kalırken labirent ve içindeki oyuncu birlikte **sola doğru kayar**; 4 yönlü kaydırmayla kırmızı duvarlara (anında yenilgi) ve soldaki ışına değmeden sağdaki çıkışa ulaşılır. **Faz 5:** Boyut yarıklarından (`COSMIC_RIFT_GAUNTLET`) her oynayışta rastgele sırada önceki bossların rastgele fazlarından rastgele `8–10` atak çıkar (son faz atakları kısaltılmış: `12` hiddet vuruşu, `10` klon, `4` görünmez melek vuruşu); tamamına dayanınca yarıklar çöker ve Astralis **`10.0s`** sersemler.

## Dikkat Edilmesi Gereken Kritik Bugfix'ler (Tekrarlamayın)

- **Başlatma Sırası NPE:** `CombatEngine` içinde `rng`, `state`'ten önce tanımlanmalıdır.
- **İlk Kare Donması (`SurfaceSyncGroup 1000ms`):** `CombatSoundEngine` (`SoundPool` + `res/raw/sfx_*.m4a`, 165 KB toplam) yüklemesini arka plan iş parçacığında, `CombatScreen` görsel çözümlemelerini `Dispatchers.IO`'da ve `hideSystemBars()` çağrısını `decorView.post` içinde tutun.
- **Derleme & CI İmza:** Kök `.env.example` silinmemeli (`Secrets Gradle Plugin` zorunlu kılar); CI imzası `.github/ci-debug.keystore.b64` üzerinden gelir (`debug.keystore` repoda bırakılmamalı).
- **Zemin / Tünel Geçme / Oyuncu Kayması:**
  - Zıplamada zemin altına düşmeyi önlemek için `nextY < 0f` sıfırlama kilidini koruyun.
  - Yüksek hızlı yatay saldırılarda oyuncuyu atlamamak (*tunneling*) için **sürekli taramalı X-segment kesişimi** kullanın.
  - Boss arkaya geçiş kayışlarında (`slideDashTimer > 0f`) `player.x`'i değiştirmeyin ve `enforceArenaBoundsAndSeparation` itmesini atlayın (oyuncu sürüklenmemeli).

## Yeni Boss Ekleme (Kısa Akış)

1. **Veri:** `BossType` (`GameModels.kt`) + `BossDefinition` (`BossDefinition.kt`, `BossCatalog`).
2. **Motor & Ses:** `CombatEngine.kt` (boss'a özel izole mekanikler) + gerekirse `CombatSoundEngine.kt` (prosedürel PCM).
3. **Görsel:** `StickmanRig.kt` + `<Boss>Renderer.kt` (`AnimeSpriteBank`/`AnimeBoneDrawer` + zorunlu prosedürel anime-cel fallback; görsel üretilecekse `docs/animation-rendering.md` Art Bible'a uyun).
4. **Arayüz & Test:** `CombatScreen.kt` + `CombatEngineTest.kt` → `./gradlew :app:testDebugUnitTest assembleDebug`.

## Güncelleme Kuralı

- Sürüm geçmişi ve rutin değişiklik özetlerini **`docs/changelogs.md`** dosyasına ekleyin (teknik ayrıntıları ilgili `docs/*.md` altına yazın).
- Kök **`agent.md`** dosyasını kısa tutun: yalnızca güncel temel değerler değiştiğinde veya ileride tekrarlanabilecek kritik bir bugfix/kural eklendiğinde güncelleyin.
