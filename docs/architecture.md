# Mimari ve Paket Yapısı (`docs/architecture.md`)

## Genel Bakış

**Kızıl Kılıç**, Jetpack Compose `Canvas` üzerinde çalışan, sabit adımlı (`fixed-timestep`) 60 FPS oyun döngüsüne sahip, tamamen çevrimdışı ve yatay (`sensorLandscape`) bir boss rush aksiyon oyunudur.

## Katmanlar ve Modüller

- **`com.example.game.model`**: Oyun durumları (`GameUiState`, `PlayerData`, `BossData`, `BossPattern`, `Projectile`, `Particle`, `SlashTrail`, `FloatingCallout`).
- **`com.example.game.boss`**: Boss veri şablonları ve AI davranışları (`BossDefinition`, `CrimsonRoninBoss`). Yeni boss'lar ekleneceğinde bu paket altına yeni `BossDefinition` implementasyonları eklenir.
- **`com.example.game.engine`**: Ana dövüş motoru (`CombatEngine`). Sabit zaman adımı, hitstop, ağır çekim zaman ölçeği (`timeScale`), `-100ms/+100ms` blok penceresi çözümü, zıplama/eğilme/kaçınma fiziği ve çarpışma kontrolü burada yürütülür.
- **`com.example.game.audio`**: Prosedürel PCM ses sentezleyici (`CombatSoundEngine`). Kılıç çarpışması, savurma, uyarı çanı, şok dalgası, büyü ışını ve ağır çekim darbe seslerini harici ses dosyası gerektirmeden düşük gecikmeyle üretir.
- **`com.example.game.render`**: İskelet poz hesaplayıcı (`StickmanRig`) ve tam ekran arena/efekt çizicisi (`ArenaRenderer`).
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

