# GitHub Actions Hızlı Derleme ve Kalıcı İmzalama (`docs/ci-build-signing.md`)

## Genel Bakış

`.github/workflows/android-build.yml` iş akışı, herhangi bir branch'e yapılan her `push` işleminde veya manuel tetiklemede (`workflow_dispatch`) hızlı önbellekli, **R8 optimize ve sabit imzalı Release APK** (`KizilKilic-v1.0.<run_number>-release.apk`) üretir; hem Actions artifact olarak yükler hem de doğrudan GitHub **Latest Release** (`make_latest: true`) olarak yayınlar.

## Üstüne Kurulabilirlik (In-Place Upgrade) Nasıl Garanti Edilir?

Android'de yeni bir APK'nın eskisini silmeden doğrudan üstüne kurulabilmesi için 3 koşul sağlanmalıdır:

1. **Sabit Paket Kimliği:** `applicationId = "com.aistudio.kizilkilic.vqxrmp"` değiştirilmez.
2. **Sabit İmza Anahtarı (Keystore):**
   - **Öncelikli Release Anahtarı (GitHub Secrets — İsteğe Bağlı):** İleride kendi özel Release anahtarınızla imzalamak isterseniz GitHub repo ayarlarında şu 3 Secret'ı tanımlamanız yeterlidir (`keyAlias = "upload"`):
     - `KEYSTORE_BASE64` (`.jks` dosyasının base64 çıktısı)
     - `STORE_PASSWORD`
     - `KEY_PASSWORD`
   - **Varsayılan Kalıcı Upload Anahtarı (Sıfır Kurulum):** Secret tanımlı değilse iş akışı önce `.github/ci-upload.keystore.b64` dosyasını `my-upload-key.jks` olarak çözer (`alias = "upload"`, `STORE_PASSWORD`/`KEY_PASSWORD = "android"`). Bu dosya yoksa yedek olarak `.github/ci-debug.keystore.b64` çözülüp `keytool -changealias` ile `upload` alias'ına dönüştürülür (ikisi aynı 2048-bit RSA sertifikasını paylaşır). Böylece GitHub'dan ve yerel Windows derlemelerinden çıkan tüm sürümler birbirinin üstüne doğrudan kurulur.
3. **Artan `versionCode`:** GitHub Actions her çalıştırmada `-PciVersionCode=${{ github.run_number }}` ve `-PciVersionName=1.0.${{ github.run_number }}` parametrelerini geçirir. Yerel derlemelerde varsayılan `1` / `"1.0"` korunur.

## Yerel Windows Release Derlemesi (`gradlew.bat` & `build-release.bat`)

- **`build-release.bat`:** Çift tıklamayla veya terminalden kök dizinde `gradlew.bat :app:assembleRelease --no-configuration-cache` komutunu çalıştırıp `app\build\outputs\apk\release\app-release.apk` çıktısını üretir.
- **Otomatik İmza Hazırlığı (`gradlew.bat`):** Özel `KEYSTORE_PATH` / `STORE_PASSWORD` verilmemişse `.github/ci-upload.keystore.b64` dosyasını `keytool` gerektirmeden PowerShell ile doğrudan `my-upload-key.jks` olarak (ve gerekiyorsa `.github/ci-debug.keystore.b64` dosyasını `debug.keystore` olarak) çözer ve varsayılan imza ortam değişkenlerini (`android`) ayarlar.
- **`.gitignore` Koruması:** Derleme çıktıları (`app/build/`, `**/build/`, `.build-outputs/`) ile çözülmüş keystore dosyaları (`debug.keystore`, `my-upload-key.jks`) GitHub senkronizasyonuna takılmaması ve repoya sızmaması için kök `.gitignore` içinde hariç tutulur.

## Hız Optimizasyonları

- `gradle/actions/setup-gradle@v4` ile Gradle bağımlılık ve build önbelleği otomatik saklanır.
- Android SDK 37 platformu `actions/cache@v4` ile önbelleklenir.
- `concurrency` kuralı ile art arda push yapıldığında eski bekleyen iş akışları otomatik iptal edilir.
- Hızlı APK çıktısı için yalnızca `:app:assembleRelease` görevi `--build-cache --parallel --no-daemon` bayraklarıyla çalıştırılır; APK hem Actions artifact (`KizilKilic-Release-APK-v1.0.<run_number>`) hem de GitHub Latest Release (`v1.0.<run_number>`) olarak yayınlanır.

---

## Ayrıntılı Değişiklik ve Hata Kayıtları

- **v1.1 (CI/İmzalama):** `.github/workflows/android-build.yml` eklendi, `app/build.gradle.kts` içinde `ciVersionCode` / `ciVersionName` desteği tanımlandı (`signingConfigs` ve `debug.keystore.base64` değiştirilmeden korundu).
- **Bug Fix — GitHub'da Eksik `debug.keystore.base64` Hatası:** AI Studio'nun GitHub senkronizasyonu kök dizindeki `debug.keystore.base64` dosyasını dışarıda bıraktığı için iş akışı keystore bulamayıp `exit code 1` veriyordu. Projeye dokunulmadan `.github/ci-debug.keystore.b64` altında kalıcı CI imza anahtarı oluşturuldu ve iş akışı öncelikle bu dosyayı çözecek şekilde güncellendi.
- **Bug Fix — Eksik `.env.example` (`Secrets Gradle Plugin`) Derleme Hatası:** `app/build.gradle.kts` içindeki `secrets { propertiesFileName = ".env"; defaultPropertiesFileName = ".env.example" }` yapılandırması proje değerlendirme aşamasında kök `.env.example` dosyasını bulamadığı için `Failed to notify project evaluation listener` (`FileNotFoundException`) hatasıyla derlemeyi kırıyordu. Uygulama herhangi bir API anahtarı kullanmadığından, gereksiz secret uyarısı veya APK paylaşım kısıtlaması tetiklememek için yalnızca yorum satırları içeren kök `.env.example` dosyası eklendi.
- **v1.43 (R8 Release APK Latest Release, Tüm Branch Push Tetiklemesi, Otomatik İmzalamalı Windows `gradlew.bat` & GitHub Sync `.gitignore` Düzeltmesi):** `.github/workflows/android-build.yml` artık herhangi bir branch'e yapılan her `push` işleminde (veya manuel `workflow_dispatch` çalıştırmasında) `.github/ci-upload.keystore.b64` ile R8 optimize, kalıcı imzalı Release APK (`KizilKilic-v1.0.<run_number>-release.apk`) üretip doğrudan GitHub **Latest Release** (`make_latest: true`) olarak yayınlar. AI Studio GitHub senkronizasyonunun `app/build` (`260+ MB`) derleme çıktılarına takılmasını önlemek için kök `.gitignore` dosyasına `app/build/`, `**/build/`, `.build-outputs/` ve `my-upload-key.jks` kuralları eklendi; Windows masaüstü derlemeleri için `keytool` gerektirmeden doğrudan `upload` alias'lı aynı sertifikayı taşıyan `.github/ci-upload.keystore.b64` eklendi ve `gradlew.bat` bunu otomatik çözüp imza ortam değişkenlerini (`STORE_PASSWORD`/`KEY_PASSWORD`) ayarlayacak şekilde güncellendi.
