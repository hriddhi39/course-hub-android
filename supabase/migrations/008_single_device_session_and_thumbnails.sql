-- Course Hub v2.6.3 — Strict Single Device Session + Course Thumbnails Storage RLS
-- Safe & idempotent: run once in Supabase Dashboard -> SQL Editor

-- 1. Single Device Session columns on profiles
ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS active_session_id TEXT,
  ADD COLUMN IF NOT EXISTS active_device_label TEXT,
  ADD COLUMN IF NOT EXISTS active_session_updated_at TIMESTAMPTZ;

-- 2. Ensure profiles table broadcasts Realtime UPDATE events
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_publication_tables
    WHERE pubname = 'supabase_realtime'
      AND schemaname = 'public'
      AND tablename = 'profiles'
  ) THEN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.profiles;
  END IF;
END $$;

-- 3. Secure RPC for claiming exclusive single-device session (admins exempt)
CREATE OR REPLACE FUNCTION public.claim_single_device_session(
  p_session_id TEXT,
  p_device_label TEXT DEFAULT 'Unknown Device'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_user_id UUID := auth.uid();
  v_is_admin BOOLEAN := FALSE;
BEGIN
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;

  IF p_session_id IS NULL OR length(trim(p_session_id)) < 16 THEN
    RAISE EXCEPTION 'INVALID_SESSION_ID';
  END IF;

  SELECT EXISTS (
    SELECT 1
    FROM public.user_roles
    WHERE user_id = v_user_id
      AND role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
  ) INTO v_is_admin;

  IF v_is_admin THEN
    RETURN jsonb_build_object(
      'ok', true,
      'enforced', false,
      'isAdmin', true,
      'sessionId', p_session_id
    );
  END IF;

  UPDATE public.profiles
  SET
    active_session_id = p_session_id,
    active_device_label = COALESCE(NULLIF(trim(p_device_label), ''), 'Unknown Device'),
    active_session_updated_at = NOW()
  WHERE id = v_user_id;

  UPDATE public.user_sessions
  SET
    is_revoked = TRUE,
    revoked_at = NOW()
  WHERE user_id = v_user_id
    AND is_revoked = FALSE;

  INSERT INTO public.user_sessions (user_id, device_label, is_revoked)
  VALUES (
    v_user_id,
    COALESCE(NULLIF(trim(p_device_label), ''), 'Unknown Device'),
    FALSE
  );

  RETURN jsonb_build_object(
    'ok', true,
    'enforced', true,
    'isAdmin', false,
    'sessionId', p_session_id
  );
END;
$$;

REVOKE ALL ON FUNCTION public.claim_single_device_session(TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.claim_single_device_session(TEXT, TEXT) TO authenticated;

-- 4. Course Thumbnails Storage Bucket & Admin RLS Policies
INSERT INTO storage.buckets (id, name, public, file_size_limit)
VALUES ('course-thumbnails', 'course-thumbnails', true, 5242880)
ON CONFLICT (id) DO UPDATE SET public = true, file_size_limit = 5242880;

DROP POLICY IF EXISTS "Admins can upload course thumbnails" ON storage.objects;
CREATE POLICY "Admins can upload course thumbnails"
    ON storage.objects FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'course-thumbnails'
        AND EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

DROP POLICY IF EXISTS "Admins can update course thumbnails" ON storage.objects;
CREATE POLICY "Admins can update course thumbnails"
    ON storage.objects FOR UPDATE TO authenticated
    USING (
        bucket_id = 'course-thumbnails'
        AND EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    )
    WITH CHECK (
        bucket_id = 'course-thumbnails'
        AND EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

DROP POLICY IF EXISTS "Admins can delete course thumbnails" ON storage.objects;
CREATE POLICY "Admins can delete course thumbnails"
    ON storage.objects FOR DELETE TO authenticated
    USING (
        bucket_id = 'course-thumbnails'
        AND EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

DROP POLICY IF EXISTS "Anyone can view course thumbnails" ON storage.objects;
CREATE POLICY "Anyone can view course thumbnails"
    ON storage.objects FOR SELECT TO public
    USING (bucket_id = 'course-thumbnails');
