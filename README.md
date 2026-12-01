# Course Hub — Native Android Application (`com.coursehub.hriddhi.lms`)

Production-ready native Android application for **Course Hub LMS** (`https://course-hub-one-opal.vercel.app`), built with **Kotlin**, **Jetpack Compose**, **Clean Architecture + MVVM**, **Hilt**, **Supabase Kotlin SDK**, **Room + WorkManager**, **Firebase Cloud Messaging (FCM)**, **Dual-Engine Video Player (YouTube Unlisted + Media3 Ready)**, and a **Verified Built-In App Update System**.

> This is a 100% genuine native Android application — NOT a WebView wrapper.

---

## Key Features

- **Exact Liquid Fluid Glass Design Identity:** Dark Glass (`#07090F`) and Light Glass (`#F2F5FB`) themes, 4-color Prismatic Aura (`#A3E635`, `#38BDF8`, `#A855F7`, `#FB923C`), spinning Prismatic Avatar Ring, floating pill navigation bar, haptic press springs, shimmer loading skeletons, and Android reduced-motion accessibility compliance.
- **Complete Student Panel:** Dashboard, Marketplace with search/filter, Contact-to-Enroll workflow (email + Direct Admin Chat), My Courses, Video Classroom (YouTube Unlisted + Media3 ready), Timestamped Notes, Protected PDF/DOCX Vault with dynamic drifting user watermark, Offline Downloads (`allow_download` enforced), and Automatic Offline Progress Sync.
- **Complete Admin & Super Admin Panels:** Live Admin Inbox with unread counts, Student management (create with temp password, suspend/activate, reset password, terminate all active sessions), Manual Enrollment grant/revoke, Course/Module/Lesson management, Announcements broadcast, plus Super Admin Role Management, Live Platform Settings (Maintenance Mode, Registration Toggle, Contact Info), and Immutable Audit & Security Logs. All privileged operations are verified server-side.
- **Low-Latency Real-Time Messaging + Admin Push Notifications:** Incremental Supabase Realtime message updates, optimistic `SENDING → SENT / FAILED` delivery with tap-to-retry, cursor pagination, image uploads, and **device-level FCM push notifications** whenever a student sends a message (from either Web or Android) — even when the admin app is closed or in the background.
- **Security & Privacy:** Android Keystore-backed `EncryptedSharedPreferences` session storage, HTTPS-only `network_security_config.xml`, server-side RBAC, zero privileged keys inside the APK, and `FLAG_SECURE` applied to Video Classroom, Document Vault, Private Chat, and Admin/Super Admin screens.
  - *Security Note:* `FLAG_SECURE` blocks standard Android screenshots, standard screen recording of protected windows, and recent-task previews wherever Android supports it, but no app can guarantee 100% immunity against external cameras, rooted devices, or hardware capture.
- **Built-In Verified App Update System:** Checks GitHub Releases (or a custom JSON manifest), displays release notes & download progress, supports optional and `[MANDATORY]` updates, verifies **SHA-256 checksum** AND **APK signing certificate match** against the installed app before triggering Android's package installer.

---

## Quick Start (Local Development)

1. Open `course-hub-android/` in **Android Studio Ladybug (2024.2+)** with **JDK 17**.
2. Copy `local.properties.example` to `local.properties` and fill in your public client values:
   ```properties
   SUPABASE_URL=https://YOUR_PROJECT.supabase.co
   SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_PUBLIC_KEY
   API_BASE_URL=https://course-hub-one-opal.vercel.app
   UPDATE_REPO_OWNER=YOUR_GITHUB_USERNAME
   UPDATE_REPO_NAME=course-hub-android
   ```
3. Place your Firebase Android config file at `app/google-services.json` (see `docs/FIREBASE_FCM_SETUP.md`).
4. Apply the small non-breaking backend patch from `../website-backend-patch/` to your existing website repo & Supabase SQL Editor (see `../website-backend-patch/APPLY_PATCH_README.md`).
5. Sync Gradle and run on an Android 8.0+ (API 26+) device or emulator.

---

## GitHub Actions Secrets Checklist

In your GitHub Android repository → **Settings → Secrets and variables → Actions**, add:

| Secret Name | Required? | Description |
| :--- | :--- | :--- |
| `SUPABASE_URL` | Required | Public Supabase project URL |
| `SUPABASE_ANON_KEY` | Required | Public Supabase `anon` key (protected by RLS) |
| `API_BASE_URL` | Optional | Defaults to `https://course-hub-one-opal.vercel.app` |
| `GOOGLE_SERVICES_JSON_BASE64` | Required for FCM | Base64-encoded `app/google-services.json` |
| `ANDROID_KEYSTORE_BASE64` | Required for Release APK | Base64-encoded `.jks` signing keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Required for Release APK | Keystore password |
| `ANDROID_KEY_ALIAS` | Required for Release APK | Key alias |
| `ANDROID_KEY_PASSWORD` | Required for Release APK | Key password |

**NEVER** put `SUPABASE_SERVICE_ROLE_KEY` or Firebase Service Account private keys in the Android repository! Those belong strictly in **Vercel Environment Variables**.

---

## Additional Documentation

- [`docs/API_INTEGRATION.md`](docs/API_INTEGRATION.md) — Complete endpoint reference, authentication, payloads & error handling.
- [`docs/FIREBASE_FCM_SETUP.md`](docs/FIREBASE_FCM_SETUP.md) — Firebase Console, `google-services.json`, and Vercel FCM HTTP v1 setup.
- [`docs/RELEASE_AND_UPDATE_GUIDE.md`](docs/RELEASE_AND_UPDATE_GUIDE.md) — Creating signing keystores, releasing new APKs via GitHub Actions, and triggering optional/mandatory in-app updates.
