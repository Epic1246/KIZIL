# Kombat ve Blok Mekaniği (`docs/combat-mechanics.md`)

## -100ms / +100ms Zamanlamalı Blok Sistemi (Toplam 200ms)

Oyuncu ekranın sol yarısına dokunduğunda blok girişimi tetiklenir. Önden basılı tutma veya spam engellenir:

1. **Erken Pencere (`+100ms` — Temastan en fazla 0.10s önce):**
   - Oyuncu sol yarıya dokunduğunda `parryWindowTimer = 0.105f` (105ms — yarım kare emniyet payı) aktif olur.
   - Bu süre içinde boss'un bloklanabilir kılıç saldırısı temas anına ulaşırsa **Mükemmel Blok** gerçekleşir.
   - Eğer bu pencere içinde temas olmazsa oyuncu kısa bir boşa savunma (`PARRY_WHIFF`, `0.24s`) durumuna girer ve bu sürede tekrar blok başlatamaz (önden basma cezası).
2. **Geç Pencere (`-100ms` — Temastan en fazla 0.10s sonra):**
   - Boss'un bloklanabilir kılıç vuruşu temas anına ulaştığında oyuncu henüz bloğa basmamışsa (ve whiff/kaçınma/zıplama içinde değilse), hasar anında uygulanmak yerine `pendingImpact` adlı **`0.100f` (100ms) gecikme tamponuna (grace buffer)** alınır.
   - Bu `100ms` boyunca darbe kılıç temas noktasında kısa bir gerilim parlamasıyla bekler.
   - Oyuncu bu `100ms` içinde sol yarıya dokunursa darbe geriye dönük olarak **Mükemmel Blok**'a çevrilir ve oyuncu **0 hasar** alır!
   - `100ms` dolduğunda hâlâ blok basılmadıysa hasar kesinleşir ve oyuncu sarsılır (`HURT`).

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
- **Uzun Zıplama (Yukarı Kaydır):** Yüksek sıçrama hızı (`vy = 860f`) ve kontrollü düşük yerçekimi (`g = 1580f`) ile ~`1.08s` uzun havada kalma süresi sağlar. Boss'un **Gökyüzü Çöküşü** yer şok dalgasının üstünden rahatça atlamak için tasarlanmıştır.
- **Eğilme (Aşağı Kaydır):** `0.78s` boyunca karakteri alçak kılıç gardı pozisyonuna indirir (`hurtboxTop` yarıya iner). Boss'un **Kızıl Işın** büyü saldırısının altından hasarsız geçmek için kullanılır. (Tekrar aşağı kaydırılarak süresi yenilenebilir.)
- **Kaçınma / Hareket (Sol / Sağ Kaydır):** `0.28s` süren hızlı ileri/geri atılma (`dodge`) + ilk `0.22s` boyunca **tam dokunulmazlık (i-frames)**. Bloklanamayan kızıl saldırılardan kurtulmak ve mesafe ayarlamak için temel araçtır.

---

## Ayrıntılı Değişiklik ve Hata Kayıtları

- **v1.0**: `-100ms/+100ms` iki yönlü blok tamponu ve tam kombo bloğu ağır çekim karşı saldırısı uygulandı.
