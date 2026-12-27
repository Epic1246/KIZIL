# GitHub Actions Hızlı Derleme ve Kalıcı İmzalama (`docs/ci-build-signing.md`)

## Genel Bakış

`.github/workflows/android-build.yml` iş akışı, her `main`/`master` push işleminde veya manuel tetiklemede (`workflow_dispatch`) hızlı önbellekli ve **sabit imzalı** APK üretir.

## Üstüne Kurulabilirlik (In-Place Upgrade) Nasıl Garanti Edilir?

Android'de yeni bir APK'nın eskisini silmeden doğrudan üstüne kurulabilmesi için 3 koşul sağlanmalıdır:

1. **Sabit Paket Kimliği:** `applicationId = "com.aistudio.kizilkilic.vqxrmp"` değiştirilmez.
2. **Sabit İmza Anahtarı (Keystore):**
   - **Varsayılan (Sıfır Kurulum):** İş akışı `.github/ci-debug.keystore.b64` dosyasını çözer (`debug.keystore`) ve APK'yı her GitHub derlemesinde aynı sertifikayla (10.000 gün geçerli 2048-bit RSA) imzalar. Böylece GitHub'dan alınan tüm sonraki sürümler eskisinin üstüne doğrudan kurulur.
   - **İsteğe Bağlı Release Anahtarı (GitHub Secrets):** İleride kendi özel Release anahtarınızla imzalamak isterseniz GitHub repo ayarlarında şu 3 Secret'ı tanımlamanız yeterlidir (`keyAlias = "upload"`):
     - `KEYSTORE_BASE64` (`.jks` dosyasının base64 çıktısı)
     - `STORE_PASSWORD`
     - `KEY_PASSWORD`
     Bu 3 Secret tanımlıysa iş akışı otomatik olarak `:app:assembleRelease` ile imzalı Release APK üretir.
3. **Artan `versionCode`:** GitHub Actions her çalıştırmada `-PciVersionCode=${{ github.run_number }}` ve `-PciVersionName=1.0.${{ github.run_number }}` parametrelerini geçirir. Yerel derlemelerde varsayılan `1` / `"1.0"` korunur.

## Hız Optimizasyonları

- `gradle/actions/setup-gradle@v4` ile Gradle bağımlılık ve build önbelleği otomatik saklanır.
- Android SDK 37 platformu `actions/cache@v4` ile önbelleklenir.
- `concurrency` kuralı ile art arda push yapıldığında eski bekleyen iş akışları otomatik iptal edilir.
- Hızlı APK çıktısı için yalnızca hedef `assemble*` görevi `--build-cache --parallel --no-daemon` bayraklarıyla çalıştırılır ve APK doğrudan Actions artifact olarak (`KizilKilic-APK-v1.0.<run_number>`) indirilebilir hâle gelir.

---

## Ayrıntılı Değişiklik ve Hata Kayıtları

- **v1.1 (CI/İmzalama):** `.github/workflows/android-build.yml` eklendi, `app/build.gradle.kts` içinde `ciVersionCode` / `ciVersionName` desteği tanımlandı (`signingConfigs` ve `debug.keystore.base64` değiştirilmeden korundu).
- **Bug Fix — GitHub'da Eksik `debug.keystore.base64` Hatası:** AI Studio'nun GitHub senkronizasyonu kök dizindeki `debug.keystore.base64` dosyasını dışarıda bıraktığı için iş akışı keystore bulamayıp `exit code 1` veriyordu. Projeye dokunulmadan `.github/ci-debug.keystore.b64` altında kalıcı CI imza anahtarı oluşturuldu ve iş akışı öncelikle bu dosyayı çözecek şekilde güncellendi.
- **Bug Fix — Eksik `.env.example` (`Secrets Gradle Plugin`) Derleme Hatası:** `app/build.gradle.kts` içindeki `secrets { propertiesFileName = ".env"; defaultPropertiesFileName = ".env.example" }` yapılandırması proje değerlendirme aşamasında kök `.env.example` dosyasını bulamadığı için `Failed to notify project evaluation listener` (`FileNotFoundException`) hatasıyla derlemeyi kırıyordu. Uygulama herhangi bir API anahtarı kullanmadığından, gereksiz secret uyarısı veya APK paylaşım kısıtlaması tetiklememek için yalnızca yorum satırları içeren kök `.env.example` dosyası eklendi.
- **v1.43 (R8 Release APK Latest Release, Tüm Branch Push Tetiklemesi, Otomatik İmzalamalı Windows `gradlew.bat` & GitHub Sync `.gitignore` Düzeltmesi):** `.github/workflows/android-build.yml` artık herhangi bir branch'e yapılan her `push` işleminde (veya manuel `workflow_dispatch` çalıştırmasında) `.github/ci-upload.keystore.b64` ile R8 optimize, kalıcı imzalı Release APK (`KizilKilic-v1.0.<run_number>-release.apk`) üretip doğrudan GitHub **Latest Release** (`make_latest: true`) olarak yayınlar. AI Studio GitHub senkronizasyonunun `app/build` (`260+ MB`) derleme çıktılarına takılmasını önlemek için kök `.gitignore` dosyasına `app/build/`, `**/build/`, `.build-outputs/` ve `my-upload-key.jks` kuralları eklendi; Windows masaüstü derlemeleri için `keytool` gerektirmeden doğrudan `upload` alias'lı aynı sertifikayı taşıyan `.github/ci-upload.keystore.b64` eklendi ve `gradlew.bat` bunu otomatik çözüp imza ortam değişkenlerini (`STORE_PASSWORD`/`KEY_PASSWORD`) ayarlayacak şekilde güncellendi.
