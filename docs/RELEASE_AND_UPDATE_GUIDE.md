# Signing Keystore, GitHub Actions Releases & Built-In App Update Workflow

## 1. Create Your Permanent Release Signing Keystore (One-Time)
Keep this keystore safe forever — Android requires the **same signing identity** for seamless in-place APK updates.

```bash
keytool -genkeypair -v \
  -keystore coursehub-release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias coursehub_release
```

Encode it to Base64 and save to GitHub Secrets:
```bash
base64 -w 0 coursehub-release.jks
```
Add these 4 GitHub Repository Secrets:
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS` (`coursehub_release`)
- `ANDROID_KEY_PASSWORD`

## 2. Publish a Future App Update (6 Simple Steps)
1. Make your code changes in `course-hub-android/`.
2. Open `app/build.gradle.kts` and increment `versionCode` (e.g., `1 → 2`) and `versionName` (e.g., `"1.0.0" → "1.1.0"`).
3. Commit and push to `main`.
4. Tag and push the release:
   ```bash
   git tag v1.1.0
   git push origin v1.1.0
   ```
5. GitHub Actions automatically runs tests, lint, builds the signed release APK, computes its SHA-256 checksum, and creates a GitHub Release with both `.apk` and `.sha256` assets.
6. Existing Course Hub Android installations automatically discover `v1.1.0`, show the Update Dialog with release notes, download over HTTPS, verify SHA-256 + signing certificate match, and launch Android's package installer.

## 3. Mandatory Updates
To force all users to update for a critical security fix, edit the GitHub Release description and include:
```text
[MANDATORY]
VERSION_CODE: 2
Critical security update. Please update immediately.
```
