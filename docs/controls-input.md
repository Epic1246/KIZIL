# Dokunmatik ve Kaydırma Kontrol Sistemi (`docs/controls-input.md`)

## Kontrol Eşlemesi

| Hareket | İşlev | Notlar |
| :--- | :--- | :--- |
| **Ekranın Sol Yarısına Dokun** | Savunma / Zamanlamalı Blok | `-125ms / +125ms` (toplam `250ms`) penceresinde çalışır; önden basılı tutulamaz. |
| **Ekranın Sağ Yarısına Dokun** | Saldırı | 3 adımlı hızlı kılıç kombosu + yakın değilse kısa hamle. |
| **Yukarı Kaydır** | Uzun Zıplama | Yüksek ve uzun süreli yay; yer şok dalgalarının üzerinden atlar. |
| **Aşağı Kaydır** | Eğilme | Alçak duruş; yatay büyü ışınlarının altından geçer. |
| **Sağa / Sola Kaydır** | İleri / Geri Kaçınma (Dodge) | Hızlı yer değiştirme + dokunulmazlık (i-frames); bloklanamayan saldırılardan kaçış. |

## Gecikmesiz Dokunma vs Kaydırma Algoritması (`CombatGestureModifier`)

Yüksek tempolu blok oyununda dokunma gecikmesi olmamalı, ancak aynı ekran üzerinde kaydırmalar da yanlışlıkla blok/saldırı tetiklememelidir:

1. **Parmak İndiğinde (`DOWN`):** Başlangıç koordinatı (`startPos`) ve kesin zaman damgası (`downTimeNanos`) kaydedilir.
2. **Parmak Hareket Ettiğinde (`MOVE`):**
   - Hareket mesafesi `swipeThresholdPx` (`24.dp`) eşiğini geçtiği **an** (parmak kalkmasını beklemeden!) baskın eksene göre 4 yönden biri tetiklenir (`SWIPE_UP`, `SWIPE_DOWN`, `SWIPE_LEFT`, `SWIPE_RIGHT`) ve bu parmak izi tüketilir (`gestureConsumed = true`).
3. **Parmak Kalktığında (`UP`):**
   - Eğer kaydırma tetiklenmediyse: ekran genişliğinin yarısına (`size.width / 2f`) göre sol yarıda **Parry/Blok**, sağ yarıda **Saldırı** tetiklenir.
   - Dokunma süresi kısa (`< 180ms`) olduğunda `downTimeNanos` ile mevcut zaman farkı telafi edilerek `-125ms / +125ms` blok penceresinde parmak kaldırma gecikmesi sıfıra yaklaştırılır!
4. **Çoklu Dokunma Desteği:** Her işaretçi (`pointerId`) bağımsız izlenebilir; örneğin bir elle kaydırma yapılırken diğer elle saldırı veya blok kesintisiz algılanır.

---

## Ayrıntılı Değişiklik ve Hata Kayıtları

- **v1.0**: Anlık kaydırma algılama (`24.dp` eşiği) ve parmak iniş zamanını telafi eden sol/sağ dokunma kontrol sistemi eklendi.
- **v1.13**: Sol dokunma blok penceresi `-150ms / +150ms` (toplam `300ms`) olarak güncellendi.
- **v1.14**: Sol dokunma blok penceresi `-125ms / +125ms` (toplam `250ms`) olarak güncellendi.
