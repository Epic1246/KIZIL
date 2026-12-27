<div align="center">

# 紅 · KIZIL KILIÇ

### *Rastgele basan kaybeder. Çeliğin ritmini okuyan kazanır.*

<p>
  <a href="https://github.com/Epic1246/KIZIL/releases/latest">
    <img src="https://img.shields.io/github/v/release/Epic1246/KIZIL?style=for-the-badge&color=C8282B&label=APK%20%C4%B0ND%C4%B0R&logo=android&logoColor=white" alt="Son Sürüm APK İndir" />
  </a>
  <img src="https://img.shields.io/badge/Android-API%2024%2B-18181D?style=for-the-badge&logo=android&logoColor=3DDC84" alt="Android 24+" />
  <img src="https://img.shields.io/badge/Kotlin%20%2B%20Compose-Saf%20Canvas-18181D?style=for-the-badge&logo=kotlin&logoColor=7F52FF" alt="Kotlin + Compose" />
  <img src="https://img.shields.io/badge/120Hz%20%7C%20%C3%87evrimd%C4%B1%C5%9F%C4%B1-Boss%20Rush-18181D?style=for-the-badge" alt="120Hz Çevrimdışı" />
</p>

<p>
  <a href="https://github.com/Epic1246/KIZIL/releases/latest">
    <strong>⬇️ SON SÜRÜM RELEASE APK'YI İNDİR (LATEST)</strong>
  </a>
</p>

<img src="app/src/main/res/drawable-nodpi/anime_bg_ronin.webp" alt="Kızıl Kılıç" width="100%" />

</div>

---

**Kızıl Kılıç**, harici oyun motoru kullanmadan saf **Kotlin + Jetpack Compose `Canvas`** üzerinde geliştirilmiş, **120Hz** destekli, tamamen çevrimdışı bir **2D Anime Boss Rush** kılıç düellosu oyunudur.

- **⚡ Ritim-Blok (Parry):** Kılıç tam değdiği anda blokla, `+5 HP` kazan. Kombonun tamamını blokladığında zaman ağırlaşır ve rakip sersemler.
- **🎯 Sıfır Sanal Buton:** Ekranı kaplayan tuşlar yok — tek dokunuşla blok/saldırı, 4 yönlü kaydırmayla zıplama, basılı eğilme ve ani kaçınma.
- **💀 5 Benzersiz Rakip + Zor Mod:** Sıralı kilitli 5 boss; biri düşmeden sonraki kapı açılmaz. Daha fazlasını isteyenler için **Zor Mod**.

---

## ⚔️ Rakipler

<table>
  <tr>
    <td align="center" width="20%">
      <img src="app/src/main/res/drawable-nodpi/anime_ronin_kf_guillotine.webp" alt="Boss 1 — Karan" height="175" /><br/>
      <strong>I · KARAN</strong><br/>
      <sub>Kızıl Ronin</sub>
    </td>
    <td align="center" width="20%">
      <img src="app/src/main/res/drawable-nodpi/anime_yukina_kf_kujiin.webp" alt="Boss 2 — Yukina" height="175" /><br/>
      <strong>II · YUKİNA</strong><br/>
      <sub>Beyaz Gölge</sub>
    </td>
    <td align="center" width="20%">
      <img src=".github/assets/boss_mystery_3.png" alt="Boss 3 — Kilitli" height="175" /><br/>
      <strong>III · ???</strong><br/>
      <sub>Kilitli</sub>
    </td>
    <td align="center" width="20%">
      <img src=".github/assets/boss_mystery_4.png" alt="Boss 4 — Kilitli" height="175" /><br/>
      <strong>IV · ???</strong><br/>
      <sub>Kilitli</sub>
    </td>
    <td align="center" width="20%">
      <img src=".github/assets/boss_mystery_5.png" alt="Boss 5 — Son Boss" height="175" /><br/>
      <strong>V · ???</strong><br/>
      <sub>Son Boss</sub>
    </td>
  </tr>
</table>

<p align="center"><em>İlk iki düelloyu aş. Gölgelerin ötesinde kimin beklediğini kılıcınla keşfet.</em></p>

---

## 🎮 Kontroller

| Sol Dokun | Sağ Dokun | ↑ Yukarı | ↓ Aşağı Tut | ← / → Yatay |
| :---: | :---: | :---: | :---: | :---: |
| 🛡️ **Blok** *(+5 HP)* | ⚔️ **Saldırı** | 🦘 **Zıpla** | 🥷 **Eğil** | 💨 **Kaçın** |

---

## 📲 Kurulum & Derleme

- **Android Kurulum:** [Releases → Latest](https://github.com/Epic1246/KIZIL/releases/latest) sayfasından son `KizilKilic-v1.0.x-release.apk` dosyasını indirip kurun. Tüm sürümler sabit sertifikayla imzalandığı için eski sürümü silmeden **doğrudan üstüne** kurulabilir.
- **Windows Yerel Release Derleme:** `build-release.bat`
- **Test & Debug (Linux/macOS):** `./gradlew :app:testDebugUnitTest assembleDebug`
- **Teknik Dokümantasyon:** [`docs/`](docs/)
