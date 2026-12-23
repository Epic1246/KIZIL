# İskelet Animasyon ve Sahne Çizimi (`docs/animation-rendering.md`)

## Estetik Çöp Adam İskelet Sistemi (`StickmanRig`)

Kaba tek çizgi çöp adamlar yerine her karakter **12 eklemli + silah + kumaş fizikli** bir prosedürel iskeletle 60 FPS akıcılıkta çizilir:

- **Eklemler:** `pelvis` (kalça merkezi), `spineMid`, `neck`, `head`, `shoulderL/R`, `elbowL/R`, `handL/R`, `kneeL/R`, `footL/R`.
- **Anatomik Kalınlık ve Kontur:** Gövde, üst/alt kollar ve uyluk/baldırlarda dinamik incelen (tapered) hatlar ve güneşe bakan kenarlarda sıcak altın **rim-light** parlak kenar çizgisi bulunur.
- **Silüet Karakter Ayrımı:**
  - **Kahraman:** Kıvrak duruş, rüzgâr ve hareket hızına bağlı çok boğumlu (Verlet/zincir takip) **dalgalanan kızıl atkı**, keskin kavisli katana ve parlayan kehribar göz çizgisi.
  - **Boss 1 (Kızıl Ronin Karan):** Daha iri heybetli silüet (`1.18x` ölçek), geniş omuz zırhı silüeti, hilal/boynuzlu ronin kabuto başlığı, rüzgârda savrulan yırtık savaş pelerini, uzun nodachi kılıcı ve Faz 2'de alevlenen kor gözler.

## Animasyon Okunabilirliği ve Anahtar Kare (Keyframe) Interpolasyonu

Her saldırı 3 aşamalı pürüzsüz eğri (cubic/ease-in-out) interpolasyonuyla 60 FPS'de akar:
1. **Hazırlık (Wind-up / Anticipation):** Kılıç belirgin şekilde geriye çekilir, omuzlar ve gövde bükülür. Temas anından ~`220ms` önce kılıç ucunda keskin bir **parıltı çakması (glint star)** belirir; bu, oyuncuya tam blok ritmini gözle okuma imkânı verir.
2. **Aktif Kesik (Active Slash):** Hızlı gövde dönüşü ve kılıç ucunun son 8-12 karelik geçmişinden üretilen parlak degrade **kılıç izi şeridi (slash ribbon)**.
3. **Takip ve Toparlanma (Follow-through / Recovery):** Ağırlık aktarımı ve kılıcın doğal sönümlenmesi.

## Yakın Plan Kamera ve Gün Batımı Atmosferi

- **Yakın Plan Çerçeve:** Karakterler dikey ekran yüksekliğinin ~`%56 - %64`'ünü kaplar. Kamera iki karakterin orta noktasını yumuşak yaylanma (`lerp`) ile izler.
- **Dinamik Yakınlaştırma:**
  - Normal düello: `1.0f` (yakın plan).
  - Boss gökyüzüne sıçradığında: `0.86f` (boss'un iniş açısını rahat görmek için hafif geri çekilme).
  - Mükemmel blok: anlık `1.06f` darbe yakınlaşması.
  - Ağır çekim karşı saldırı: `1.32f` sinematik yakın plan + koyu vinyet + radyal hız çizgileri.
- **Katmanlı Arka Plan:** `img_sunset_arena_bg` statik gün batımı silüet sanatı, üzerine Faz 2'de devreye giren **Kızıl Tutulma** renk katmanı, sürüklenen kor tanecikleri ve taş zeminde yansıyan güneş parıltısı.

---

## Ayrıntılı Değişiklik ve Hata Kayıtları

- **v1.0**: 12 eklemli interpolasyonlu iskelet sistemi, kumaş/atkı kuyruk fiziği, kılıç izi şeritleri ve yakın plan dinamik kamera eklendi.
- **v1.2 (Aydınlık Gün Batımı & İzlenebilir Kılıç Eğrileri):** Arka plan görseli sıcak aydınlatma `ColorMatrix` filtresi ve merkez ufuk altın parıltısıyla belirgin biçimde aydınlatıldı, koyu üst/alt perdeler hafifletildi. `StickmanRig.computeBossSwordPose` seçili `StrikeTimingPreset` eğrisiyle (`EASE_IN_QUAD`, `LINEAR_WEIGHTED`, `EASE_IN_CUBIC`, `EASE_IN_OUT_SINE`) birebir senkronize edildi; parıltı çakması temas anına doğru yükselerek blok anını netleştirir.
- **v1.3 (Güneşli Gündüz Atmosferi, Estetik Samuray Çöp Adamlar & 99 Vuruş Korku Tipografisi):**
  - *Güneşli Gündüz Arka Planı (`drawDaylightBackdrop`):* Aynı `img_sunset_arena_bg` dağ/torii görseli korunarak mavi-gündüz `ColorMatrix` dönüşümü, açık gökyüzü mavisi katmanı, parlak yüksek gündüz güneşi ve çapraz güneş ışınları (god rays) ile aydınlık güneşli gündüz atmosferine geçirildi.
  - *Estetik Çöp Adam Yükseltmesi:* Uzuvlar düz yamuk yerine kavisli atletik konturla (`quadraticTo`) çizilir. Kahramana çift kuyruklu alın bandı, rüzgârda savrulan bel kuşağı (`sash`), anime saç silüeti, belde kılıç kını (`saya`), metalik gradyanlı katana ve blokta yeşil-altın şifa halkası eklendi. Boss 1'e iki katmanlı kızıl astarlı pelerin, bel zırh plakaları (`kusazuri`), iki kademeli omuzluk (`sode`), ense zırhlı kıvrık boynuzlu kabuto ve Faz 2/Frenzy 99'da alevlenen göz kuyruğu eklendi.
  - *Korkunç 99 Vuruş Tipografisi & Fırtına Gökyüzü:* `FRENZY_99` sırasında gündüz gökyüzü kan kızılı fırtına ve yıldırımlara bürünür; üst-ortada titreyen, çift katmanlı kızıl gölgeli dev `Cinzel` tipografi (`99 VURUŞ` -> `1 / 99` .. `99 / 99`) ve hızlanma barı belirir.
- **v1.4 (İnceltilmiş Düşman Kılıç Kızıllığı, Ani Blok Sekmesi & Boss Üstü Kompakt 1/3 Kutusu):**
  - *Daha Sade Düşman Kılıcı ve İzi:* Normal fazlarda Boss kılıcının kenar rengi keskin çelik tonuna (`0xFFD6CED4` Faz 1, `0xFFE6B4B8` Faz 2) çekildi; `drawSlashRibbon` içinde Boss kılıç izi opaklığı (`opacityScale = 0.34f`, `edgeAlphaScale = 0.42f`) azaltılarak abartısız, okunaklı bir kızıl efekt elde edildi (bloklanamayan `UNBLOCKABLE_THRUST` uyarısı netliğini korur).
  - *Ani Geri Savrulma Poz Katmanı (`StickmanRig.computeBossPose`):* `parryRecoilTimer > 0` iken üst gövde `-18°`, omuz/dirsek/kılıç açısı ani bir kırbaç eğrisiyle (`u * u`) keskin biçimde geriye (`138° / 162° / 186°`) savrulup hızla sıradaki saldırı pozuna döner.
  - *Boss Üstünde Kompakt `1/3` Kutusu (`BossOverheadComboBadge`):* Ekran ortasındaki büyük `1 / 3` bandı ve Boss can barı altındaki sayaç kaldırılarak Boss başlığının hemen üstünde dünya koordinatına sabitlenmiş küçük, ince altın çerçeveli `1/3` kutusu eklendi. `Frenzy99TerrorOverlay` (99 vuruş tipografisi ve efektleri) tamamen dokunulmadan korundu.
- **v1.5 (Detaylı Samuray Modellemesi, Blok Metalik Parlaması, Kan Efektleri, Temiz `1/3`, Ürkütücü Önlenemez & Yukarı Alınmış 99 Vuruş Başlığı):**
  - *Katmanlı Samuray Modellemesi (`CharacterRenderer.kt`):* Karakter çizimi ayrı modüle alınarak çok katmanlı kıyafet ve zırh detayları işlendi. **Kahraman:** koyu çivit kimono + açık omuz haori yelek, katlı kızıl-altın yaka (`eri`), rüzgârla savrulan etek uçları, pilili bol `hakama` pantolon, çapraz sargılı `kyahan` tozluklar, düğümlü `obi` kuşağı, kavisli lakeli kın (`saya`), katmanlı saç tutamları + alın bandı ve `hamon`/oluk detaylı katana. **Boss 1:** çift katmanlı yırtık savaş pelerini, 4 lamelli + kızıl bağcıklı (`odoshi`) `O-Yoroi` göğüs zırhı ve klan arması, 4 parçalı `kusazuri` etek zırhı, 3 kademeli `O-Sode` omuzluklar, plakalı kol/bacak zırhları (`kote` / `suneate`), 3 kademeli ense zırhlı (`shikoro`) boynuzlu `Kabuto` miğfer, `Menpo` şeytan yarım maskesi ve püsküllü ağır `nodachi`.
  - *Başarılı Blokta Metalik Parlama (`ParryMetallicFlash`):* Her başarılı blokta kılıç temas noktasında gümüş-beyaz çekirdek, eğimli anamorfik çelik ışık çizgisi, 4 uçlu ince parlama iğnesi ve genişleyen çelik halka (`drawParryMetallicFlashes`) oynar; tam ekran flaşı hafifletilerek (`0.13f`) lokal metalik parıltı öne çıkarıldı.
  - *Kan ve Zemin Lekesi Efektleri (`ParticleKind.BLOOD_DROP`, `BLOOD_MIST`, `BloodStain`):* Et isabetlerinde yönlü parlak kan damlacıkları, yayılan koyu kızıl kan sisi ve yere düşen damlalardan oluşan, taş teras üstünde zamanla solan kalıcı kan lekeleri (`drawBloodStains`) eklendi.
  - *HUD ve Tipografi İyileştirmeleri (`CombatScreen.kt`):* `BossOverheadComboBadge` içindeki küçük kareler kaldırılarak yalnızca sade `1/3` metni bırakıldı. `UNBLOCKABLE_THRUST` için üst-ortada hafif titreyen, koyu kızıl hayalet gölgeli `Cinzel` tipografili `UnblockableDreadBanner` (`ÖNLENEMEZ`) eklendi. `Frenzy99TerrorOverlay` metin boyutu (`50.sp / 56.sp`) hiç küçültülmeden üst kenara (`padding(top = 0.dp)`, daraltılmış satır/iç boşluk) alınarak karakterlerin üstünü kapatması önlendi.
- **v1.6 (Sağda Dev 99-Vuruş Tipografisi, Baş Üstü `危` Kanji İşareti, Dikey Giyotin Aura & Eşit Oyuncu Savuruş Eğrisi):**
  - *Sağ Kenarda Dev `Frenzy99TerrorOverlay` (`CombatScreen.kt`):* 99 vuruş korku tipografisi ekranın üstünden sağ kenara (`Alignment.CenterEnd`, sağa yaslı) taşındı ve ana sayaç `84.sp` dev `Cinzel` boyutuna (`28.sp` `/ 99` ve `22.sp` `VURUŞ` etiketiyle) büyütüldü; böylece merkezdeki kılıç düellosu tamamen açık ve görünür kaldı.
  - *Baş Üstü Özel `危` Kanji Uyarısı (`CharacterRenderer.drawKanjiPerilSigil`):* Eski üst-orta `UnblockableDreadBanner` ve elmas `!` işareti kaldırılarak Boss'un başının hemen üstünde kaligrafik 6 fırça darbeli (siyah mürekkep gölgesi + kızıl gövde + kor-beyaz çekirdek) Japonca **`危`** Kanji mührü ve altında hafif `← →` kaçınma okları eklendi.
  - *Düz Baş Üstü İnfaz Pozu & Dikey Aura (`StickmanRig` & `ArenaRenderer`):* `BossAction.UNBLOCKABLE_THRUST` pozu kılıcı iki elle başın tam üstüne dikip (`116°`) kübik Keskin İvme kırbacıyla zemine dikey indiren giyotin darbesine dönüştürüldü; `drawBossTelegraphAuras` Boss'un önünde dikey kızıl darbe sütunu ve zemin etki halkası çizer. Kahraman `ATTACK_1/2/3/AIR_SLASH` pozları da `HERO_WINDUP_FRAC` (`0.28f`) + `s^3` Keskin İvme kamçı eğrisiyle düşman kılıç ağırlığına birebir uyarlandı.
- **v1.7 (Daha Belirgin Dev `危` Kanji, Dinamik Sağ/Sol `124.sp` 99-Vuruş & `3.0s` Sersemleme Göstergesi):**
  - *Çok Daha Belirgin `危` Kanji (`CharacterRenderer.drawKanjiPerilSigil`):* Boyut `tr.len(38f)`'den `tr.len(68f)` + ilk `0.18s` çarpıcı açılış büyümesine çıkarıldı; koyu mürekkep patlama halesi (`0.94f` opaklık), çift nabızlı kızıl halka, kalınlaştırılmış 3 katmanlı kaligrafi fırçaları ve daha büyük altın `← →` kaçınma okları eklendi.
  - *Dinamik Sağ/Sol Dev 99-Vuruş Tipografisi (`Frenzy99TerrorOverlay`):* Ana sayaç `124.sp` üç katmanlı kızıl gölgeli dev `Cinzel` boyutuna büyütüldü ve `boss.x >= player.x` kontrolüyle Boss sağdaysa ekranın sağ kenarında (`Alignment.CenterEnd`), soldaysa sol kenarında (`Alignment.CenterStart`) aynalanmış degradeyle belirir.
  - *3 Saniyelik Sersemleme Göstergesi:* `BossAction.STAGGERED` sırasında Boss miğferi etrafında dönen 3 altın yıldız (`CharacterRenderer`) ve başının üstünde kalan süreyi gösteren kompakt `SERSEMLEDİ 3.0s` çubuğu (`BossOverheadStaggerBadge`) çizilir.
- **v1.8 (`KunoichiRenderer`, İkiz Klon & `0.50x` Büyük Zoom-Out 100 Klon Uçan Tekme Görselleri):**
  - *Beyaz Gölge Yukina Modellemesi (`KunoichiRenderer.kt`):* İnci beyazı kunoichi tuniği, yan yırtmaçlı savaş eteği, koyu önkol/baldır sargıları, belinde canlı kırmızı `obi` kuşağı ve dinamik rüzgâr fizikli kırmızı kuşak kuyrukları (`drawFlowingRibbon`), kırmızı kurdeleli uzun siyah at kuyruğu, beyaz ninja maskesi, parlayan kızıl göz ve gümüş-beyaz `ninjato` kılıcı çizildi.
  - *Faz 2 İkiz Klon (`drawTwinClone` & `StickmanRig.computeTwinClonePose`):* Aynı beyaz-kırmızı kunoichi silüeti parlak gümüş-kızıl klon halesi, bağımsız kılıç izi (`twinCloneTrail`), temas gölgesi ve kılıç ucu parıltısıyla sahnenin karşı tarafında çizilir.
  - *Faz 3 100-Klon Panoramik Zoom-Out (`drawCloneStorm100` & `StickmanRig.computeFlyingKickPose`):* Kamera `0.50x` ölçeğe uzaklaşır; ufukta ve gökyüzünde 100 klonu simgeleyen beyaz-kırmızı silüet sürüsü, her uçan tekme için kırmızı-beyaz yörünge çizgisi + küçülen zemin hedef halkası, dalış açısına göre eğilen uçan tekme kunoichi silüetleri, aerodinamik beyaz-kırmızı dalış izleri ve inişte ninja duman halkası (`smoke poof`) çizilir.
  - *Boss 2 HUD & Seçici (`CombatScreen.kt`):* Ana ekranda canlı önizlemeli **Boss I / Boss II** seçici kartları, Boss 2 için 3 fazlı (`%66 / %33` çentikli + `FAZ III` rozetli) can barı, Faz 2 `İKİZ GÖLGE` rozeti, Faz 3 üst-orta `CloneStorm100Overlay` (`completed / 100`) sayacı ve Boss 1 zafer ekranında `SONRAKİ BOSS: YUKİNA` butonu eklendi.
- **v1.9 (Stil Sahibi `2.50x` Kahraman Saldırı Animasyonları, 100 Katı Klon & 3 Farklı Tekme Görseli):**
  - *Yenilenen `2.50x` Kahraman Saldırı Koreografisi (`StickmanRig`, `CombatEngine`, `CharacterRenderer`):* Düz yukarı-aşağı kesikler kaldırıldı; **`ATTACK_1`** alçak belden öne doğru atılan şimşek *iaijutsu* yatay çekişi, **`ATTACK_2`** gövde burguyla yükselen ters hilal aparkat kesiği, **`ATTACK_3`** yaylı sıçrama yaylı (`hopOffset`) 360° **Kızıl Kasırga** bitiricisi + 2 katlı altın-turuncu hayalet izi (`CharacterRenderer`), **`AIR_SLASH`** ise akrobatik havada dönen yarımay kesiği olarak yenilendi ve her biri için `addPlayerSwordTrail` üzerinde ayrı kıvrımlı kılıç izleri üretildi.
  - *100 Tamamen Katı (`alpha = 1.0f`) Klon & Hafif Hız Efekti (`KunoichiRenderer.drawCloneStorm100`):* Henüz saldırmamış tüm kalan klonlar (`CLONE_STORM_SLOTS`) arenanın üstünde ve iki yanında soluk/silik olmadan tamamen katı beyaz-kırmızı kunoichi figürleri olarak görünür. Sırayla tek tek fırlayan aktif klon da tam katı (`alpha = 1.0f`) çizilir; arkasında hafif gümüş-beyaz tek hayalet izi (`drawGhostSilhouette`, `0.24f`) ve 3 ince rüzgâr hız çizgisi bulunur.
  - *3 Farklı Tekme Pozu & Renk Kodlu Yörünge VFX (`StickmanRig.computeFlyingKickPose`, `KunoichiRenderer`):*
    - **`OVERHEAD_DIVE`:** Dikey/çapraz kartal dalış tekmesi, kırmızı yörünge hattı ve zemin hedef halkası (`←/→`).
    - **`SIDE_HIGH_KICK` (Yan-Üst — Eğil):** Gövde yatay havada uzanan klasik **`Tobi Yoko-Geri`** yan uçan tekme pozu, mor-lila yüksek şerit hattı ve genişleyen mor şok halkaları (`↓`).
    - **`SIDE_LOW_SWEEP` (Yan-Alt — Zıpla):** Gövde zemine yapışık geriye yaslı alçak **ejderha kayma süpürmesi** pozu, altın-amber zemin ray hattı ve taş sürtünme kıvılcımları (`↑`).
- **v1.11 (Sinematik `2.35s` Faz 2 Klonlama Efekti & Estetik 100 Uzak Klon Formasyonu):**
  - *3 Aşamalı Faz 2 Klonlama Ritüeli (`KunoichiRenderer.drawKunoichiPhase2SplitEffect`, `StickmanRig`):*
    - **Aşama 1 (`0.00–0.34`):** Yukina iki elini göğsünde birleştiren *kuji-in* ninja mührü pozuna geçer; ay ışığı atmosfer karartması, dönen 8 yapraklı nilüfer mührü ve gövdesinden titreşerek ayrılan klon yankıları belirir (`zoom = 1.12f`).
    - **Aşama 2 (`0.34–0.78`):** Beyaz-kızıl çift şok dalgası patlar; gerçek Yukina ve İkiz Klon tek noktadan (`splitOriginX`) zıt yönlere kavisli havada süzülüşle ayrılırken aralarında parlak çift sarmallı beyaz/kızıl ipek şeritleri, hareket art izleri ve savrulan taç yaprakları uzanır (`zoom = 0.84f`).
    - **Aşama 3 (`0.78–1.00`):** İki beden sağ ve sol kanatlara aynalı iniş yapar; senkronize baş üstü kılıç gardı + kılıç ucu parlama yıldızları, zeminde hilal mühürleri ve kahramanın üzerinden gerilen ince kızıl kader ipi belirir.
  - *Estetik 100 Uzak Klon Dizilimi & Detaylı Silüetler (`CLONE_STORM_SLOTS`, `KunoichiRenderer.drawAestheticPerchedClone`):* Düz satır ızgarası yerine 64 yukarıdan klon 3 zarif **Japon Hilal Gökyüzü Yayına**, 36 yan klon ise sol/sağ çapraz shinobi kademelerine dizildi. Uzaktaki her klon basit çizgiler yerine tamamen katı (`alpha = 1.0f`) şekillendirilmiş beyaz kimono tuniği + yan yırtmaçlı etek, kırmızı V-yaka, rüzgârda kıvrılan siyah yüksek at kuyruğu + kırmızı `obi` kuşağı, beyaz ninja maskesi, parlayan kızıl göz, ince ay halesi ve saldırı tipine özgü hazır dövüş pozuyla çizilir.
- **v1.12 (100-Beden Fırtınasında Uçan Cisim Yerine Yukina'nın Asıl Tam Bedeni: Yukarıdan Takip Edilebilir Zıplama & Kenarlardan 60 FPS Koşu):**
  - *Gerçek Tam Beden Çizimi (`KunoichiRenderer.drawFlyingKickCloneFigure`, `drawCloneStorm100`):* Eski eğik mermi/parlayan ayak topu efekti tamamen kaldırıldı. Saldıran her beden artık Yukina'nın **asıl tam ölçekli (`scale = 1.02f`)** modeli (`drawKunoichiBody`, çekili gümüş-beyaz `ninjato` kılıcı, dinamik çok boğumlu kırmızı bel `obi` kuşağı ve taş zemin gölgesi) ile çizilir.
  - *Yukarıdan Takip Edilebilir Zıplama & Kenarlardan Yüksek Hızlı Shinobi Koşusu (`StickmanRig.computeFlyingKickPose`):* Yukarıdan inen 64 beden parabolik sıçrayış yayıyla dikey/atletik ninja atlayışı yapıp zemine 3 noktalı iniş çömelmesiyle iner; kenarlardan gelen 36 beden ise `y = 0f` taş zeminde bacakları 60 FPS ritmik adım döngüsüyle (`sin(worldTime * 36f)`) pompalayan, gövdesi öne eğik ve topuklarından kıvılcım saçan gerçek **shinobi koşusu** animasyonuyla geçer.




