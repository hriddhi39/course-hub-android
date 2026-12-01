# Course Hub Android — Backend & API Integration Reference

Base URL: `https://course-hub-one-opal.vercel.app`  
Authentication Header (Native Android): `Authorization: Bearer <supabase_access_token>`

## 1. Existing Next.js API Routes (Reused Directly)

| API Name | Endpoint | Method | Auth / Permission | Request | Response | Errors |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Document Signed Access | `/api/documents/{docId}/access` | `GET` | Active user + active enrollment (or admin) | Path `docId` | `{ signedUrl, allowDownload, fileType }` | `403`, `404`, `500` |
| Load Chat Messages | `/api/chat/messages` | `GET` | Active user (own conv) or admin | Query `conversationId`, optional `before`, `limit` | `{ messages, hasMore, oldestTimestamp }` | `400`, `403` |
| Send Chat Message | `/api/chat/messages` | `POST` | Active user (own conv) or admin | `{ conversationId, body?, attachmentPath?, attachmentMime? }` | `{ message }` (+ triggers FCM push to admins when student sends) | `400`, `403` |
| Upload Chat Image | `/api/chat/upload` | `POST` | Active user (own conv) or admin | `multipart`: `file` (PNG/JPG/WebP <= 5MB), `conversationId` | `{ path }` | `400`, `403` |
| Sync Lesson Progress | `/api/progress` | `POST` | Active enrolled user or admin | `{ courseId, lessonId, lastPositionSeconds, isCompleted }` | `{ progress, progressPercent }` | `400`, `403` |
| Save Student Note | `/api/progress` | `PUT` | Active enrolled user or admin | `{ courseId, lessonId, noteContent, timestampSeconds }` | `{ note }` | `400`, `403` |
| Log Security Event | `/api/security/event` | `POST` | Active user | `{ eventType, details }` | `{ ok: true }` | `400` |
| Admin Students | `/api/admin/students` | `GET`/`POST` | Admin (`manage_students`); `delete` = `super_admin` | `POST`: `{ action: create\|suspend\|activate\|reset_password\|terminate_sessions\|delete, ... }` | `{ students }` / `{ ok: true }` | `400`, `403` |
| Admin Courses | `/api/admin/courses` | `GET`/`POST` | Admin (`manage_courses`) | `POST`: `{ entity: course\|module\|lesson\|toggle_lesson_lock\|delete_course, ... }` | `{ courses, modules, lessons, categories }` | `400`, `403` |
| Admin Enrollments | `/api/admin/enrollments` | `GET`/`POST` | Admin (`manage_enrollments`) | `POST`: `{ userId, courseId, status, isFreeGrant, amountRecorded, expiresAt, verificationNotes }` | `{ enrollments }` / `{ enrollment }` | `400`, `403` |
| Admin Documents | `/api/admin/documents` | `GET`/`POST`/`DELETE` | Admin (`manage_courses`) | `POST` multipart PDF/DOCX; `DELETE`: `{ id }` | `{ documents }` / `{ ok: true }` | `400`, `403` |
| Admin Announcements | `/api/admin/announcements` | `POST` | Admin (`manage_messages`) | `{ title, content, targetScope, courseId? }` | `{ announcement, notifiedCount }` | `400`, `403` |
| Admin Audit Logs | `/api/admin/audit-logs` | `GET` | Any admin | None | `{ logs, securityEvents }` | `403` |
| Admin Settings | `/api/admin/settings` | `POST` | Admin | `PlatformSettingsDto` | `{ settings }` | `400`, `403` |
| Super Admin Roles | `/api/admin/roles` | `POST` | `super_admin` only | `{ userId, role, mode: add\|remove }` | `{ ok: true }` | `400`, `403` |

## 2. Newly Added Minimal Endpoints (Strictly Required for FCM Push)

| API Name | Endpoint | Method | Auth | Request | Response |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Register FCM Token | `/api/notifications/device-token` | `POST` | Active user | `{ token, platform: "android", deviceLabel, appVersion }` | `{ ok: true }` |
| Revoke FCM Token | `/api/notifications/device-token` | `DELETE` | Active user | `{ token }` | `{ ok: true }` |

## 3. Direct Supabase Kotlin SDK Tables (RLS-Protected)

Used directly for Auth, Realtime, and low-latency reads: `profiles`, `user_roles`, `platform_settings`, `courses`, `course_modules`, `lessons`, `enrollments`, `course_progress`, `lesson_progress`, `documents`, `student_notes`, `direct_conversations`, `direct_messages`, `notifications`, `announcements`, `user_sessions`.
