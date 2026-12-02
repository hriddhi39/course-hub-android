-- Course Hub v2.3.0: Live Student Activity & Presence Tracker
-- Run this script once in Supabase Dashboard -> SQL Editor

CREATE TABLE IF NOT EXISTS public.student_live_activity (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    is_online BOOLEAN NOT NULL DEFAULT FALSE,
    is_watching BOOLEAN NOT NULL DEFAULT FALSE,
    current_course_id UUID NULL REFERENCES public.courses(id) ON DELETE SET NULL,
    current_course_title TEXT NULL,
    current_chapter_title TEXT NULL,
    current_lesson_id UUID NULL REFERENCES public.lessons(id) ON DELETE SET NULL,
    current_lesson_title TEXT NULL,
    last_active_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_login_at TIMESTAMPTZ NULL,
    last_watched_course_title TEXT NULL,
    last_watched_lesson_title TEXT NULL,
    last_watched_at TIMESTAMPTZ NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_student_live_activity_online
    ON public.student_live_activity (is_online DESC, last_active_at DESC);

ALTER TABLE public.student_live_activity ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users can view own live activity" ON public.student_live_activity;
CREATE POLICY "Users can view own live activity"
    ON public.student_live_activity
    FOR SELECT
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can insert own live activity" ON public.student_live_activity;
CREATE POLICY "Users can insert own live activity"
    ON public.student_live_activity
    FOR INSERT
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can update own live activity" ON public.student_live_activity;
CREATE POLICY "Users can update own live activity"
    ON public.student_live_activity
    FOR UPDATE
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Admins can view all live activity" ON public.student_live_activity;
CREATE POLICY "Admins can view all live activity"
    ON public.student_live_activity
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.student_live_activity;
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;
