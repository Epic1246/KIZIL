# Kombat ve Blok Mekaniği (`docs/combat-mechanics.md`)

## -125ms / +125ms Zamanlamalı Blok Sistemi (Toplam 250ms)

Oyuncu ekranın sol yarısına dokunduğunda blok girişimi tetiklenir. Önden basılı tutma veya spam engellenir:

1. **Erken Pencere (`+125ms` — Temastan en fazla 0.125s önce):**
   - Oyuncu sol yarıya dokunduğunda `parryWindowTimer = 0.130f` (130ms — yarım kare emniyet payı) aktif olur.
   - Bu süre içinde boss'un bloklanabilir kılıç saldırısı temas anına ulaşırsa **Mükemmel Blok** gerçekleşir.
   - Eğer bu pencere içinde temas olmazsa oyuncu kısa bir boşa savunma (`PARRY_WHIFF`, `0.24s`) durumuna girer ve bu sürede tekrar blok başlatamaz (önden basma cezası).
2. **Geç Pencere (`-125ms` — Temastan en fazla 0.125s sonra):**
   - Boss'un bloklanabilir kılıç vuruşu temas anına ulaştığında oyuncu henüz bloğa basmamışsa (ve whiff/kaçınma/zıplama içinde değilse), hasar anında uygulanmak yerine `pendingImpact` adlı **`0.125f` (125ms) gecikme tamponuna (grace buffer)** alınır.
   - Bu `125ms` boyunca darbe kılıç temas noktasında kısa bir gerilim parlamasıyla bekler.
   - Oyuncu bu `125ms` içinde sol yarıya dokunursa darbe geriye dönük olarak **Mükemmel Blok**'a çevrilir ve oyuncu **0 hasar** alır!
   - `125ms` dolduğunda hâlâ blok basılmadıysa hasar kesinleşir ve oyuncu sarsılır (`HURT`).

## Çoklu Vuruş Kombo Bloğu ve Ağır Çekim Karşı Saldırı

- Boss'un 2, 3 veya 4 vuruşluk kılıç kombolarında her vuruş `comboHitsParried / totalComboHits` olarak izlenir.
- Her başarılı blokta:
  - `hitstop = 0.055s`, yönlü altın kıvılcım patlaması, kamera darbesi ve yüksek çınlama sesi tetiklenir.
  - HUD'da blok zinciri kristalleri sırayla yanar.
- **Tüm vuruşlar bloklandığında (`totalComboHits >= 2 && comboHitsParried == totalComboHits`):**
  - Otomatik olarak **`SLOWMO_COUNTER` (Kızıl Karşı Darbe)** başlar!
  - Zaman ölçeği (`timeScale`) `0.18f` (ağır çekim) seviyesine iner, kamera iki silüete dramatik şekilde yakınlaşır (`cameraZoom = 1.32f`), arka planda radyal hız çizgileri ve koyu sinematik vinyet belirir.
  - Kahraman boss'un savrulan kılıcının içinden geçerek 3 kademeli sinematik altın-kızıl kesik atar.
  - Boss ağır hasar alır (`2` vuruşlu kombo: `135`, `3` vuruşlu kombo: `195`, `4` vuruşlu Faz 2 kombosu: `260` hasar) ve kısa süre sersemler.

## Saldırı, Zıplama, Eğilme ve Kaçınma

- **Oyuncu Saldırısı (Sağ Dokun):** 3 vuruşlu hızlı kombo (`SLASH_1`, `SLASH_2`, `SLASH_3`). Mesafe biraz açıksa öne doğru kısa bir atak adımı atar. Her temas boss'a `22 / 26 / 34` hasar verir.
- **Hızlı Zıplama (Yukarı Kaydır):** Hızlı ve çevik sıçrama (`vy = 1240f`, `g = 3420f`) ile ~`0.72s` havada kalma ve `225` birim tepe yüksekliği sağlar. Boss'un `76` birimlik **Gökyüzü Çöküşü** şok dalgasının üstünden rahatça ve seri biçimde atlar.
- **Eğilme (Aşağı Kaydır):** `0.78s` boyunca karakteri alçak kılıç gardı pozisyonuna indirir (`hurtboxTop` yarıya iner). Boss'un **Kızıl Işın** büyü saldırısının altından hasarsız geçmek için kullanılır. (Tekrar aşağı kaydırılarak süresi yenilenebilir.)
- **Kaçınma / Hareket (Sol / Sağ Kaydır):** `0.28s` süren hızlı ileri/geri atılma (`dodge`) + ilk `0.22s` boyunca **tam dokunulmazlık (i-frames)**. Bloklanamayan kızıl saldırılardan kurtulmak ve mesafe ayarlamak için temel araçtır.

---

## Ayrıntılı Değişiklik ve Hata Kayıtları

- **v1.0**: `-100ms/+100ms` iki yönlü blok tamponu ve tam kombo bloğu ağır çekim karşı saldırısı uygulandı.
- **v1.2 (Bug Fix — Zıplama Zeminden Düşme & Vuruş Zamanlama Dengesi):**
  - *Zıplama Bug'ı:* `updatePlayer` içindeki `if (nextY > 0f || nextVy > 0f)` koşulu, yere iniş karesinde `nextY < 0` ve `nextVy < 0` olduğunda bloğu atlayarak oyuncunun zemin altına (`y < 0`) düşmesine yol açıyordu. Koşul `p.y > 0f || nextY > 0f || nextVy != 0f` ve mutlak `nextY < 0f` sıfırlama kilidi ile düzeltildi; zıplama daha seri olacak şekilde (`vy=1240`, `g=3420`) hızlandırıldı.
  - *4 Vuruş Animasyon Ayarı (`StrikeTimingPreset`):* Gerinme (`windup`) süresi kısaltılıp vuruş ilerleyişi (`active`) uzatıldı; temas anı salınımın `0.76–0.82` noktasına çekilerek kılıcın gelişini gözle izleyip blok zamanlaması yapmak kolaylaştırıldı. Ana menü ve duraklatma menüsüne 4 seçenek eklendi (`1. Dengeli Yay`, `2. Ağır Savuruş`, `3. Keskin İvme`, `4. Hızlı Ritim`).
- **v1.3 (Keskin İvme 4 Saldırı Hızı, Mıknatıslı Mesafe, +5 Can Blok & 99 Vuruş Spam Blok):**
  - *4 Saldırı Hızı Seçeneği (`AttackSpeedPreset`):* Kullanıcı seçimi olan **3. Keskin İvme** (`t^3` kamçı eğrisi, `impactProgress = 0.82f`) sabitlendi; menüden seçilebilen 4 hız kademesi eklendi (`1. Akıcı 1.25x`, `2. Hızlı 1.48x`, `3. Çok Hızlı 1.75x`, `4. Şimşek 2.05x`).
  - *Mıknatıslı Otomatik Mesafe:* Karakterlerin iç içe girmesini önlemek için minimum ayrım `118u`, ideal kılıç çarpışma mesafesi `178u` yapıldı. Hem oyuncu hem boss saldırı başlattığında pozisyon mıknatıs gibi otomatik `178u` ideal mesafeye hizalanır (`attackStartX -> attackTargetX`, `magnetBossToIdealDistance`).
  - *Parry ile `+5 HP` İyileşme:* Her başarılı Mükemmel Blok (`triggerParrySuccess`) oyuncuya `+5` can yeniler (`PARRY_HEAL_HP = 5`), HUD can çubuğunda zümrüt `+5` parıltısı ve kahraman etrafında şifa halkası oynar.
  - *99 Vuruş Fırtınasında Parmak Spam Bloğu:* `BossAction.FRENZY_99` sırasında vuruş aralığı `0.46s`'den `0.105s`'ye hızlanırken `frenzyCurrentStrikeDur < 0.24f` olduğunda whiff kilidi devre dışı bırakılır; böylece parmak spam hızıyla peş peşe blok basmak akıcı ve kesintisiz çalışır.
- **v1.4 (1.25x Sabit Kılıç Hızı, Erken 35–40. Vuruş Spam Temposu & Gecikmesiz Blok Sekmesi):**
  - *Sabit `1.25x` Kılıç Hızı:* `AttackSpeedPreset.FLUID` (`1.25x` + Keskin İvme `t^3` eğrisi) kalıcı standart hız olarak kilitlendi; ana menü ve duraklatma ekranındaki geçici 4'lü hız test seçicisi kaldırıldı.
  - *Erken 99 Vuruş Hızlanması (`frenzyStrikeDuration`):* Fırtına yine `0.46s` okunabilir hızda başlar ancak `rampHits = 37f` (35–40. vuruşlar) civarında `0.115s` parmak spam temposuna ulaşır; kalan 38–99 arası vuruşlarda hafifçe `0.098s`'ye kadar sıkılaşır.
  - *Gecikmesiz Ani Blok Kılıç Sekmesi (`parryRecoilTimer`):* Her başarılı blokta `BossState.parryRecoilTimer` (`0.13s`, 99 vuruşta `0.055s–0.12s`) tetiklenir. Bu sayaç `hitSubTimer` ve `frenzyHitTimer`'dan tamamen bağımsız azalır; böylece düşman kılıcı anında geriye savrulurken sıradaki saldırı animasyonunu asla bekletmez.
- **v1.5 (Oyuncu `1.25x` Saldırı Hızı, Katı Blok Önceliği, 99 Vuruş Görsel-Blok Senkronu & Uzun Işında Eğilme Desteği):**
  - *Oyuncu `1.25x` Saldırı Hızı:* `ATTACK_1/2/3` (`0.22 / 0.21 / 0.29s`) ve `AIR_SLASH` (`0.24s`) süreleri `state.attackSpeedPreset.speedMultiplier` (`1.25x`) ile bölünerek kahramanın kılıç hızı Boss ile eşit akıcılığa çıkarıldı.
  - *Katı Blok > Saldırı Önceliği:* `onParryInput()`, kahraman henüz temas etmemiş bir saldırıdayken basılırsa atağı anında iptal eder (`attackHitDealt = false`, `queuedAttack = false`, `vx = 0f`) ve hasar vermeden doğrudan `PARRY_STANCE` veya `-100ms` tampon çözümüne geçer. `onAttackInput()` ise `PARRY_STANCE`, `PARRY_SUCCESS`, `PARRY_WHIFF` veya `parryWindowTimer > 0f` durumlarında tamamen yoksayılır; atak hiçbir zaman aktif bloku iptal edemez.
  - *99 Vuruş Görsel-Blok Senkronu Fix:* Önceki sürümde 99 vuruşluk fırtına temas kontrolünü `norm >= 0.76f` noktasında yapıp geri çekme aşaması olmadan kılıcı ışınlıyordu. `CombatEngine` ve `StickmanRig` artık ortak `FRENZY_BACKSWING_FRAC = 0.18f`, `FRENZY_IMPACT_NORM = 0.8524f` ve `frenzySwingNorm(norm)` fonksiyonunu kullanır; böylece `0.18f` pürüzsüz geri savurma ardından ileri inişte `preset.applyCurve(0.82f)` (`0.551`) noktası normal kılıç kombolarıyla birebir aynı görsel temas anında blok penceresini tetikler. Ayrıca 99 vuruş blok sekme süresi `(strikeDur * 0.28f).coerceIn(0.035f, 0.085f)` olarak sıkılaştırılarak bir sonraki vuruşa taşması engellendi.
  - *Uzun Işınlarda Eğilme Koruma:* `CROUCH_DURATION_SEC = 0.92f` oldu ve `state.beam.active` sürerken eğili durum otomatik olarak ışın bitene kadar korunur (zıplama, kaçınma, blok veya saldırıyla istenirse hâlâ bozulabilir).
- **v1.6 (Düşmanla Eşit `1.25x` Keskin İvme Oyuncu Saldırısı & Baş Üstü Kaçınılmaz Darbeye Sol/Sağ Kaçınma):**
  - *Düşmanla Eşit Oyuncu Kılıç Ağırlığı (`HERO_WINDUP_FRAC = 0.28f`, `HERO_SWING_END_FRAC = 0.92f`, `HERO_IMPACT_NORM = 0.80f`):* Kahramanın `ATTACK_1 / 2 / 3` (`0.66 / 0.62 / 0.74s`) ve `AIR_SLASH` (`0.56s`) temel süreleri `1.25x` hızla `0.528s / 0.496s / 0.592s / 0.448s` olacak şekilde düşman kılıç vuruşlarıyla (`~0.51s`) birebir aynı ağırlığa getirildi. Temas `progress >= 0.80f` (~`0.42s`) noktasında gerçekleşir; böylece oyuncu saldırı savururken düşman vurmaya başlarsa geniş bir pencere içinde Sol Dokun (Blok) ile atağı anında iptal edip hasar vermeden savunmaya geçebilir. Hasarlar `28 / 32 / 44 / 36` olarak dengelendi ve kılıç savurma sesi `progress >= 0.56f` noktasında çalarak iptal edilen gerinmelerde yanlış ses çıkması önlendi.
  - *Düz Baş Üstü Kaçınılmaz Darbe (`updateBossUnblockable`):* Saplama yerine iki elli dikey baş üstü infaz darbesine geçildi; darbe alanı `relX in -24f..226f` ve `p.y < 250f` yüksekliğini kapsadığından bloklanamaz, zıplanamaz ve eğilinerek kurtulunamaz — yalnızca **Sol/Sağ Kaydırma** (`DODGE_LEFT` / `DODGE_RIGHT`, dokunulmazlık veya menzil dışı) ile kaçılabilir.
- **v1.7 (`0.50x` Ağır Oyuncu Saldırısı & Tam Kombo Bloğunda Hasarsız `3.0s` Sersemletme):**
  - *`0.50x` Oyuncu Saldırı Hızı (`HERO_ATTACK_SPEED = 0.50f`):* Kahramanın saldırı hızı `1.25x` yerine `0.50x` olarak ayarlandı (`ATTACK_1 = 1.32s`, `ATTACK_2 = 1.24s`, `ATTACK_3 = 1.48s`, `AIR_SLASH = 0.60s`). Ağır vuruşların karşılığı olarak normal hasarlar `46 / 54 / 72 / 52`, sersemlemiş Boss'a karşı kritik ceza çarpanı `1.45x` olarak dengelendi; blok her zaman temas öncesi saldırıyı anında iptal etmeye devam eder.
  - *Tam Blokta Hasarsız `3.0s` Sersemletme (`triggerBossStagger`, `BOSS_FULL_PARRY_STAGGER_SEC = 3.0f`):* Boss'un çoklu kılıç kombosundaki tüm vuruşları bloklandığında otomatik ağır çekim hasarı uygulanmaz (`0` otomatik hasar); bunun yerine Boss'un duruşu kırılır ve tam `3.0` saniye boyunca `BossAction.STAGGERED` durumuna girerek oyuncunun kendi ağır `0.50x` saldırılarını indirmesine açık hâle gelir.
- **v1.8 (`2.50x` Hızlı Oyuncu Saldırısı, Çoklu-Saldırı Otomatik Yönlü & 10ms Beklemesiz Ardışık Blok, 10sn Ultimate Sersemleme & Fırtına Hızlı Kaçınması):**
  - *`2.50x` Oyuncu Saldırı Hızı (`HERO_ATTACK_SPEED = 2.50f`):* Kahramanın saldırı hızı `1.25x`'in tam iki katı (`2.50x` — yarı yarıya daha hızlı: `ATTACK_1 = 0.264s`, `ATTACK_2 = 0.248s`, `ATTACK_3 = 0.296s`, `AIR_SLASH = 0.168s`) olarak düzeltildi; hasarlar `26 / 30 / 42 / 30` (sersemlemiş Boss'a `1.35x`) olarak dengelendi. Blok önceliği ve temas öncesi atak iptali aynen korunur.
  - *Otomatik Yönlü & Zamanında 10ms Beklemesiz Ardışık Blok (`pendingImpacts: List<PendingImpact>`):* Boss 2'nin Faz 2 İkiz Klon kıskacı gibi sağ ve soldan üst üste gelen saldırılarda `onParryInput()` gelen saldırının konumuna (`attackerX`) göre kahramanın yüzünü otomatik çevirir (`computeAutoParryFacing`). Bir vuruş zamanında bloklandığında (`PARRY_SUCCESS`) blok bekleme süresi girmez; böylece 10ms sonra gelen ikinci bir saldırı da zamanında basıldığı sürece anında bloklanabilir. Buna karşın klasik `PARRY_WHIFF_DURATION_SEC = 0.24f` kuralına hiç dokunulmamıştır: zamanından önce/boşa basılırsa yine `PARRY_WHIFF` girer ve hasar alınır.
  - *Ultimate Sonrası `10.0s` Sersemleme (`BOSS_ULTIMATE_STAGGER_SEC = 10.0f`):* Hem Boss 1'in 99-vuruş fırtınası hem Boss 2'nin 100-klon uçan tekme fırtınası tamamlandığında Boss tam `10.0` saniye `STAGGERED` kalarak oyuncunun uzun süreli kombo yapmasını sağlar.
  - *100-Klon Fırtınasında Seri Kaçınma (`STORM_DODGE_SPEED = 940f`):* `CLONE_STORM_100` esnasında oyuncu `±720f` genişliğinde alanda ardışık sağ/sol kaydırmalarla (`0.12s` sonrası zincirlenebilir hızlı dodge) asenkron uçan tekmelerden sıyrılır.
- **v1.9 (Hasarsız Sinematik Ağır Çekim Karşı + `2.0s` Sersemleme, Yukina Sabit `1.25x` Kilidi & Fırtınada 3 Yönlü Savunma):**
  - *Hasarsız Ağır Çekim Karşı -> `2.0s` Sersemleme (`triggerSlowMoCounter`, `BOSS_FULL_PARRY_STAGGER_SEC = 2.0f`):* Bir kılıç kombosundaki tüm vuruşlar bloklandığında eski havalı ağır çekim karşı saldırı (`SLOWMO_COUNTER`, `1.18s`, 3 altın-kızıl kesik, radyal hız çizgileri, kamera yakınlaşması) yeniden tetiklenir; ancak bu karşı saldırı Boss'a **0 hasar** verir (kan/can düşüşü olmaz) ve bitiminde Boss'u hemen **`2.0` saniye** `BossAction.STAGGERED` durumuna geçirir. *(99-vuruş ve 100-tekme sonrası `BOSS_ULTIMATE_STAGGER_SEC = 10.0f` aynen korunur.)*
  - *Boss 2 Sabit `1.25x` Hız Kilidi:* `BossType.WHITE_KUNOICHI` tüm maç boyunca (`Faz 1`, `Faz 2`, İkiz Klon dâhil) faz hızlandırması olmadan sabit `AttackSpeedPreset.FLUID` (`1.25x`, `phase = 1`) hızında saldırır.
  - *100-Tekme Fırtınasında 3 Farklı Karşı Hamle:* `CLONE_STORM_100` sırasında her tekme tipine özel tepki mekaniği eklendi: **Yukarıdan Dalış (`OVERHEAD_DIVE`)** için **Sol/Sağ Kaydır (Kaçın)**, **Yan-Üst Uçan Tekme (`SIDE_HIGH_KICK`, `y = 122f`)** için **Aşağı Kaydır (Hızlı Eğil — `STORM_CROUCH_DURATION_SEC = 0.56f`, havadayken anında yere hızlı iniş destekli)** ve **Yan-Alt Zemin Süpürmesi (`SIDE_LOW_SWEEP`, `y = 24f`)** için **Yukarı Kaydır (Zıpla — eğilmeden anında iptal edilebilir)**.
- **v1.10 (Yukina Faz 2 Sıralı `8/8` Blok Ritmi):**
  - Faz 2'de gerçek Yukina ve İkiz Klon artık aynı anda veya `80ms` gibi sıkışık aralıklarla vurmaz; her vuruş arasında sabit **`~258ms`** (`8/8` sekizlik nota) ritmik mesafe bulunur (*Sağ → Sol → Sağ → Sol*). Otomatik yön çevirme ve zamanında ardışık blok akıcılığı aynen korunur.
- **v1.11 (Yukina Faz 1 Sağ↔Sol Takibi, Daha Sakin Faz 2 Aralıkları & Rahat Yan Tekme Tepkisi):**
  - Faz 1'de Yukina saldırılar arasında ve kombo içlerinde sürekli sağ/sol taraf değiştirir (`performKunoichiPhase1SideSwitch`); kahramanın otomatik yüz çeviren blok mekaniği her iki taraftan gelen darbeleri sorunsuz karşılar.
  - Faz 2 kombo sonrası dinlenme süresi `0.62s`'ye çıkarıldı ve yalnızca `2+2` (ağırlıklı) ile `3+3` vuruşluk `8/8` dizileri bırakıldı.
  - Faz 3'te yan-üst (`SIDE_HIGH_KICK`) ve yan-alt (`SIDE_LOW_SWEEP`) tekmeler yavaşlatıldığı için fırtına eğilme süresi `STORM_CROUCH_DURATION_SEC = 0.74f` olarak güncellendi; oyuncu aşağı/yukarı kaydırmayla rahatça tepki verebilir.
- **v1.12 (Bug Fix — Yandan Gelen Saldırıların Tünel Geçip Hasar Vermemesi, Faz 2 Asenkron Blok & Kesin Hasar Dengesi):**
  - *Yandan Gelen Saldırı Hasar Bug Fix (`updateBossCloneStorm100`):* Yüksek yatay hızda (`> 4400 u/s`) tek karedeki `curX` adımı `abs(curX - p.x) < 52f` nokta kontrolünün üzerinden atlayarak (tünel geçme) oyuncuya hasar vermeyebiliyordu. Hem yan zemin koşuları (`SIDE_LOW_SWEEP`, `hitHalfW = 54f`) hem yukarıdan zıplamalar (`OVERHEAD_DIVE`, `hitHalfW = 48f`) **sürekli taramalı X-segment kesişimine** (`min(prevX, curX)..max(prevX, curX)`) geçirildi; böylece zıplamayan/kaçınmayan oyuncuya her hızda ve her FPS'te kesin **`10` hasar** uygulanır.
  - *Eğilmesiz Çok Hızlı Faz 3 Savunması:* 100-beden fırtınasında eğilme tamamen kaldırıldı; yalnızca **Sol/Sağ Kaydır** (yukarıdan zıplayan bedenler) ve **Yukarı Kaydır / Zıpla** (kenarlardan zeminde koşan bedenler, `p.y >= 46f`) gerekir.
  - *Hasar Güncellemeleri:* Boss 1 **99-Vuruş** her isabet **`15` HP** (`evaluateFrenzyImpact`), Boss 2 **Yukina** normal `10` / ağır `25` / 100-beden `10` HP olarak ayarlandı.
- **v1.13 (`-150ms / +150ms` — Toplam `300ms` Blok Penceresi):**
  - *Genişletilmiş Blok Penceresi (`CombatEngine`):* `PARRY_EARLY_WINDOW_SEC = 0.155f` (+150ms + 5ms yarım kare payı), `PARRY_LATE_GRACE_SEC = 0.150f` (-150ms geç tampon) ve hızlı 99-vuruş aktif penceresi `0.175f` (minimum telafi tabanı `0.115f`) olarak güncellendi; toplam zamanlama penceresi tam **`300ms`** oldu. Ana ekran kontrol göstergesi `SOL: BLOK (±150ms)` olarak güncellendi.
- **v1.14 (`-125ms / +125ms` — Toplam `250ms` Blok Penceresi):**
  - *Dengeli Blok Penceresi (`CombatEngine`):* `PARRY_EARLY_WINDOW_SEC = 0.130f` (+125ms + 5ms yarım kare payı), `PARRY_LATE_GRACE_SEC = 0.125f` (-125ms geç tampon), hızlı 99-vuruş aktif penceresi `0.150f` ve minimum telafi tabanı `0.095f` olarak ayarlandı; toplam zamanlama penceresi tam **`250ms`** oldu. Ana ekran göstergesi `SOL: BLOK (±125ms)` oldu.
- **v1.17 (`1.25s` Tam Blok Sersemlemesi, Yere Düşmeli Ağır Saldırı Stunu & Yukina Faz 2 Sağ/Sol Yön Dönüşü):**
  - *`1.25s` Tam Blok Sersemlemesi:* `BOSS_FULL_PARRY_STAGGER_SEC = 1.25f` olarak güncellendi (`SLOWMO_COUNTER` sonrası Boss `1.25` saniye sersemler; 99-vuruş ve 100-beden sonu `10.0s` sersemleme aynen korunur).
  - *Yere Düşmeli Kısa Stun (`PlayerAction.KNOCKDOWN_STUN`, `0.66s`):* Tüm boss ağır saldırıları (`UNBLOCKABLE_THRUST`, `SKY_LEAP_SLAM` inişi/şok dalgası, `ARCANE_BEAM`) artık `applyDamageToPlayer(..., knockdownStun = true)` ile kahramanı yere düşüp hızlıca kalkan kısa bir `KNOCKDOWN_STUN` durumuna (`0.66s` süre, `0.52s` kalkış koruma i-frames) sokar.
  - *Yukina Faz 2'ye Özel Sol/Sağ Yön Dönüşü:* Yalnızca `BossType.WHITE_KUNOICHI && boss.phase == 2` iken `onDodgeSwipe` kahramanın yüzünü hareket yönüne çevirir ve `IDLE` bu yönü korur; diğer fazlarda/bosslarda genel yön kuralı değişmez.




