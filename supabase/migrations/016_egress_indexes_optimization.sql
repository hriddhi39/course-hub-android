-- Migration 016: High-impact composite indexes to minimize Supabase CPU, Disk IO & Egress
-- Safe & idempotent (CREATE INDEX IF NOT EXISTS). Run once in Supabase SQL Editor.

CREATE INDEX IF NOT EXISTS idx_courses_pub_featured
  ON public.courses (publication_status, is_free, is_featured, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_enrollments_user_status
  ON public.enrollments (user_id, status, expires_at);

CREATE INDEX IF NOT EXISTS idx_lessons_course_sort
  ON public.lessons (course_id, sort_order ASC);

CREATE INDEX IF NOT EXISTS idx_lesson_progress_user_course
  ON public.lesson_progress (user_id, course_id, is_completed);

CREATE INDEX IF NOT EXISTS idx_course_progress_user_course
  ON public.course_progress (user_id, course_id);

CREATE INDEX IF NOT EXISTS idx_notifications_user_read_created
  ON public.notifications (user_id, is_read, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_daily_study_logs_user_date
  ON public.daily_study_logs (user_id, study_date DESC);

CREATE INDEX IF NOT EXISTS idx_documents_hidden_mode_created
  ON public.documents (is_hidden, access_mode, course_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_document_student_access_user_doc
  ON public.document_student_access (user_id, document_id);
