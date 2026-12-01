# Firebase & FCM Admin Push Notifications Setup Guide

This setup ensures that whenever a student sends a message (from **either the Course Hub website OR Android app**), every authorized admin Android device receives an immediate push notification — even when the app is closed.

## Step 1: Create Firebase Project & Android App
1. Open [Firebase Console](https://console.firebase.google.com) → **Add project** (e.g., `Course Hub LMS`).
2. Click **Add app → Android**.
3. Enter Package Name: `com.coursehub.hriddhi.lms` (and optionally register a second Android app for debug: `com.coursehub.hriddhi.lms.debug`).
4. Download `google-services.json`.
5. Place `google-services.json` at `course-hub-android/app/google-services.json` for local builds.
6. For GitHub Actions CI, Base64-encode it and add it as secret `GOOGLE_SERVICES_JSON_BASE64`:
   ```bash
   base64 -w 0 app/google-services.json
   ```

## Step 2: Generate Server-Side Service Account (Vercel ONLY)
1. In Firebase Console → **Project Settings → Service Accounts**.
2. Click **Generate new private key** → download the JSON file.
3. Open your **Vercel Dashboard → course-hub-lms → Settings → Environment Variables** and add:
   - `FIREBASE_PROJECT_ID` = `project_id` from JSON
   - `FIREBASE_CLIENT_EMAIL` = `client_email` from JSON
   - `FIREBASE_PRIVATE_KEY` = `private_key` from JSON (keep the `\n` newlines intact)
4. Redeploy your Vercel site after applying `website-backend-patch/`.

## Step 3: Run Supabase Migration 004
1. Open **Supabase Dashboard → SQL Editor**.
2. Paste and run `website-backend-patch/supabase/migrations/004_fcm_and_security_hardening.sql`.
3. Sign into the Android app with your Admin/Super Admin account — the app automatically registers its FCM token into `public.user_device_tokens`.

## Step 4: Verify End-to-End
1. Close/swipe away the Admin Android app completely.
2. Log into the website (or another phone) as a Student and send a message in Direct Chat.
3. Within 1–3 seconds, the Admin device receives **"New Student Message"** with the student's name and preview. Tapping it opens that exact conversation directly.
