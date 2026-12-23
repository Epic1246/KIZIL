# GitHub Actions Hızlı Derleme ve Kalıcı İmzalama (`docs/ci-build-signing.md`)

## Genel Bakış

`.github/workflows/android-build.yml` iş akışı, her `main`/`master` push işleminde veya manuel tetiklemede (`workflow_dispatch`) hızlı önbellekli ve **sabit imzalı** APK üretir.

## Üstüne Kurulabilirlik (In-Place Upgrade) Nasıl Garanti Edilir?

Android'de yeni bir APK'nın eskisini silmeden doğrudan üstüne kurulabilmesi için 3 koşul sağlanmalıdır:

1. **Sabit Paket Kimliği:** `applicationId = "com.aistudio.kizilkilic.vqxrmp"` değiştirilmez.
2. **Sabit İmza Anahtarı (Keystore):**
   - **Varsayılan (Sıfır Kurulum):** İş akışı repo kökündeki sabit `debug.keystore.base64` dosyasını çözer (`debug.keystore`) ve APK'yı her derlemede aynı sertifikayla imzalar. Bu sertifika AI Studio derlemeleriyle de birebir aynıdır; böylece sonraki tüm sürümler eskisinin üstüne doğrudan kurulur.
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
