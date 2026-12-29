# Stable APK signing

Android requires the same signing certificate for in-place updates to an installed package.
GitHub's disposable runners do not necessarily share a debug signing key. The previous
prototype did not configure a permanent key, so updates can conflict with an installed APK.

## One-time setup (Windows with JDK 17)

1. In PowerShell, generate a private signing key:
   ~~~powershell
   keytool -genkeypair -v -keystore quickdash-signing.jks -alias quickdash -keyalg RSA -keysize 3072 -validity 10000 -storetype PKCS12
   ~~~
   Choose a strong password and keep a secure backup of the file and password.
2. Copy the key file's base64 representation:
   ~~~powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path ".\quickdash-signing.jks").Path)) | Set-Clipboard
   ~~~
3. In repository Settings > Secrets and variables > Actions, create repository secrets:
   - QD_KEYSTORE_BASE64: paste the copied base64 value
   - QD_STORE_PASSWORD: the keystore password
   - QD_KEY_ALIAS: quickdash
   - QD_KEY_PASSWORD: the key password (for PKCS12 this is usually the same as the store password)
4. Run Build Android APK from Actions. A signed release APK will appear in the artifact.
5. Keep the signing key unchanged for every future update. Never commit it or the passwords.

Without these secrets, the workflow still makes a debug APK for testing, but updating
another independently signed build is not guaranteed. A new signing key cannot replace
the existing app in place; retain restaurant packages and note progress before uninstalling
the old QuickDash Assistant. Do not uninstall QuickDash Store.

Signing is not Play Protect approval. If Android or Google blocks installation for security
reasons, use the official review or authorized distribution process rather than bypassing it.

The APK artifact includes SHA256.txt (APK file digest) and SIGNING-CERTIFICATE.txt
(certificate information). These are different hashes.
