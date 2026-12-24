# Mimari ve Paket Yapısı (`docs/architecture.md`)

## Genel Bakış

**Kızıl Kılıç**, Jetpack Compose `Canvas` üzerinde çalışan, sabit adımlı (`fixed-timestep`) 60 FPS oyun döngüsüne sahip, tamamen çevrimdışı ve yatay (`sensorLandscape`) bir boss rush aksiyon oyunudur.

## Katmanlar ve Modüller

- **`com.example.game.model`**: Oyun durumları (`GameUiState`, `PlayerData`, `BossData`, `BossPattern`, `Projectile`, `Particle`, `SlashTrail`, `FloatingCallout`).
- **`com.example.game.boss`**: Boss veri şablonları ve katalog (`BossDefinition`, `BossCatalog`, `CrimsonRoninBoss`, `WhiteShadowKunoichiBoss`). Yeni boss ekleneceğinde bu paket altına yeni `BossDefinition` implementasyonu eklenip `BossCatalog` listesine bağlanır.
- **`com.example.game.engine`**: Ana dövüş motoru (`CombatEngine`). Sabit zaman adımı, hitstop, ağır çekim zaman ölçeği (`timeScale`), `-150ms/+150ms` (`300ms`) blok penceresi çözümü, zıplama/eğilme/kaçınma fiziği ve çarpışma kontrolü burada yürütülür.
- **`com.example.game.audio`**: Prosedürel PCM ses sentezleyici (`CombatSoundEngine`). Kılıç çarpışması, savurma, uyarı çanı, şok dalgası, büyü ışını ve ağır çekim darbe seslerini harici ses dosyası gerektirmeden `Dispatchers.IO` / arka plan iş parçacığında düşük gecikmeyle üretir.
- **`com.example.game.render`**: İskelet poz hesaplayıcı (`StickmanRig`), asenkron 2D anime sprite bankası (`AnimeSpriteBank`), modüler kemik giydirici (`AnimeBoneDrawer`), karakter çizicileri (`CharacterRenderer`, `KunoichiRenderer`) ve tam ekran arena/efekt çizicisi (`ArenaRenderer`).
- **`com.example.game.input`**: Sol/sağ dokunma ve 4 yönlü kaydırmayı sıfır algılanabilir gecikmeyle ayıran özel `Modifier` (`CombatGestureModifier`).
- **`com.example.ui`**: `CombatViewModel`, `CombatScreen` (arena + HUD + başlangıç/duraklatma/sonuç katmanları) ve `ui/theme` (Cinzel + Plus Jakarta Sans, Gün Batımı renk tokenları).

## Oyun Döngüsü Akışı

1. `MainActivity`, tam ekran (`enableEdgeToEdge`) ve sistem çubuklarını gizleyen immersif yatay düzeni kurar.
2. `CombatScreen`, `LaunchedEffect` içinde `withFrameNanos` ile her karede `deltaSeconds` hesaplayıp `CombatViewModel.tick(dt)` metodunu çağırır.
3. Motor, büyük kare atlamalarını `0.05s` ile sınırlar, aktif `hitstopTimer` varsa simülasyonu dondurup sadece kamera sarsıntısını yürütür, ardından `effectiveDt = dt * timeScale` ile dövüşü ilerletir.

---

## Ayrıntılı Değişiklik ve Hata Kayıtları

- **v1.0**: İlk modüler mimari oluşturuldu. Unused Gradle bağımlılıkları (Room, Retrofit, Firebase) yorum satırına alınarak derleme süresi ve APK boyutu optimize edildi.
- **Bug Fix — `CombatEngine` Kurucu Başlatma Sırası NPE**: `CombatEngine` içinde `state = createInitialSnapshot(...)` alanı `rng` alanından önce tanımlandığı ve `spawnAmbientEmber()` içinde `state.boss.phase` okunduğu için sınıf başlatılırken `NullPointerException` oluşuyordu. `rng` alanı `state` öncesine taşındı ve `spawnAmbientEmber(randomX, isPhase2)` parametreli hâle getirilerek başlatma sırasında `state` bağımlılığı kaldırıldı; birim testlerle doğrulandı.
- **v1.5 (`CharacterRenderer` Modülerleştirme & 44.1 kHz Metalik Ses Motoru)**: Detaylı samuray kıyafet ve zırh çizimi `com.example.game.render.CharacterRenderer` dosyasına ayrıldı (`WorldTransform` paylaşımıyla). `CombatSoundEngine` örnekleme hızı `44100 Hz` ve 8 iş parçacığı havuzuna çıkarıldı; kılıç savurmaları hızlı metalik çınlamalar (`synthesizeMetallicSwing`), blok sesi çok katmanlı Sekiro-tarzı çelik bar harmonikli yankılı çarpışma (`synthesizeParryClang`), önlenemez uyarısı ürkütücü minör-ikili çan (`synthesizeDangerBell`) ve uzun ışınlar için `beamFireLongBuf` eklendi.
- **v1.6 (Gerçekçi Sert Dövme Çelik Fiziksel Ses Sentezi)**: `CombatSoundEngine` içindeki kılıç sesleri yumuşak tonlardan gerçekçi sert çelik akustiğine geçirildi: `synthesizeRealisticSteelSwing` 2-kutuplu rezonant bant geçiren aerodinamik hava yarılması (*tachikaze*) + soğuk çelik ağız hışırtısı üretir; `synthesizeHardSteelClang` asimetrik sert kırpmalı geniş bant çelik çarpma çatlaması (`0–11ms`), `3.4–5.2 kHz` kılıç-kılıca sürtünme cızırtısı (`blade scrape`) ve FM darbe uyarılı Euler-Bernoulli dövme çelik öz-modlarıyla (`1385–9950 Hz`) sert metalik çarpışma verir; `synthesizeRealisticSteelHit` FM çelik yarma + darbe kütlesi, `synthesizeDangerBell` ise derin davul + bıçak çekişi + karanlık demir gongu birleştirir.
- **Bug Fix — `SurfaceSyncGroup: Failed to receive transaction ready in 1000ms` (Soğuk Başlangıç Donması)**: `CombatViewModel` ilk Compose karesinde oluşurken `CombatSoundEngine` kurucusu 30+ adet 44.1 kHz PCM tamponunu (~3.5 milyon `sin`/`exp` hesabı) ve `CombatScreen` arka plan JPEG bitmap'ini ana iş parçacığında (Main Thread) senkron üretip çözüyordu; bu da ilk pencere çizimini >1000ms geciktiriyordu. Tüm ses sentezi `CombatSoundEngine` içinde arka plan iş parçacığına (`@Volatile bank: SoundBank?`) taşınıp iç döngüler çarpımsal üstel sönümleme ile hızlandırıldı, `backdropBitmap` `produceState` + `Dispatchers.IO` üzerinden asenkron yüklenmeye alındı ve `MainActivity.hideSystemBars()` çağrısı `setContent` sonrası `window.decorView.post` içine alınarak ilk kare sıfır gecikmeyle teslim edilir hâle getirildi.
- **v1.7 (Uzun Süreli Keskin Çınlamalı Metalik Kılıç Sesleri)**: `CombatSoundEngine` içinde kısa "tık" hissi veren gürültü ağırlıklı vuruşlar kaldırılarak uzun süreli keskin çelik çınlamasına (*çınnn*) geçildi: blok sesleri `0.84–0.98s` (`baseDecay = 3.15`, `2.1–9.4 kHz` yüksek-Q çelik harmonikleri + titreşimli akustik kuyruk), 99-vuruş blokları `0.36s` (`baseDecay = 7.4`), kılıç savurmaları `0.28–0.34s` ve et/zırh isabeti `0.42s` keskin metalik çınlama içerecek şekilde yeniden sentezlendi; eşzamanlı ses havuzu `10` iş parçacığına çıkarıldı.
- **v1.8 (Çoklu Boss Katalog Mimarisi, `KunoichiRenderer` & Klon/Uçan Tekme Sesleri)**: `BossDefinition` 3 fazlı boss desteğine (`BossType`, `totalPhases`, `phase3HpThresholdRatio`, `BossCatalog`) genişletilerek `WhiteShadowKunoichiBoss` (Boss 2) eklendi; `CombatEngine` eşzamanlı çoklu darbe tamponuna (`pendingImpacts: List<PendingImpact>`), `TwinCloneState` kıskacına ve `FlyingKickClone` 100-klon fırtınasına yükseltildi; Boss 2 görselleri `com.example.game.render.KunoichiRenderer` modülüne ayrıldı ve `CombatSoundEngine` içine `ClonePoof` (ninja duman patlaması) ile `FlyingKickWhoosh` (yüksek hızlı uçan tekme rüzgâr kesişi) prosedürel PCM tamponları eklendi.





