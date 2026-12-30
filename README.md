# Course Hub — Native Android Learning Platform (`com.coursehub.hriddhi.lms`)

Production-ready native Android learning platform built with **Kotlin**, **Jetpack Compose**, **Hilt**, **Supabase Kotlin SDK**, **Room**, **Media3 + YouTube Unlisted Pro Player**, and **Bespoke Liquid Glass UI**.

## What Was Fixed & Upgraded in v2.0.0
1. **Persistent Login (Zero Auto-Logout):** Properly awaits Supabase Auth initialization (`awaitInitialization()`) and caches encrypted session state locally so network hiccups or video playback never log you out.
2. **Smart Keyboard Handling:** Full `.imePadding()` + `Next/Done` keyboard actions across Login, Register, Password Reset, Chat, Notes, and Admin forms.
3. **Bespoke Liquid Glass UI:** Deep obsidian-indigo glass, subtle touch-follow sheen, crisp specular borders, pearl-white primary CTAs, circular progress ring, 7-day capsule activity chart, enrollment trajectory chart, and floating glass toast notifications.
4. **Pro Video Player:** Floating auto-hiding Liquid Glass HUD, smooth seekbar, double-tap ±10s, fullscreen landscape mode, focus mode, speed selector, previous/next lesson, and moving user identity watermark + `FLAG_SECURE`.
5. **Protected PDF & Native DOCX Viewer:** Built-in PDF renderer AND native DOCX XML parser (zero external app export), with dynamic moving watermark + `FLAG_SECURE`.
6. **Complete 10-Module Admin & Super Admin Center:** Analytics Overview, Student Management, Manual Enrollments (dropdowns, no UUID typing), Course/Module/Lesson Builder (with thumbnail upload), PDF & DOCX Vault Upload/Delete, Live Chat Inbox, Announcements, Admin Roles, Audit & Security Logs, and Live Platform Settings + Feature Toggles.
