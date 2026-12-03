-- Course Hub v2.4.0: Flexible Multi-Subject Structure, Lecture Slides & Direct PDF Storage
ALTER TABLE public.courses
    ADD COLUMN IF NOT EXISTS structure_type TEXT NOT NULL DEFAULT 'single_subject';

CREATE TABLE IF NOT EXISTS public.course_subjects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    course_id UUID NOT NULL REFERENCES public.courses(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_course_subjects_course_order
    ON public.course_subjects (course_id, sort_order ASC);

ALTER TABLE public.course_subjects ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Authenticated users can view course subjects" ON public.course_subjects;
CREATE POLICY "Authenticated users can view course subjects"
    ON public.course_subjects FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS "Admins can manage course subjects" ON public.course_subjects;
CREATE POLICY "Admins can manage course subjects"
    ON public.course_subjects FOR ALL TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

ALTER TABLE public.course_modules
    ADD COLUMN IF NOT EXISTS subject_id UUID NULL REFERENCES public.course_subjects(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_course_modules_subject_order
    ON public.course_modules (course_id, subject_id, sort_order ASC);

ALTER TABLE public.lessons
    ADD COLUMN IF NOT EXISTS slide_url TEXT NULL,
    ADD COLUMN IF NOT EXISTS slide_title TEXT NULL,
    ADD COLUMN IF NOT EXISTS document_id UUID NULL REFERENCES public.documents(id) ON DELETE SET NULL;

DROP POLICY IF EXISTS "Admins can insert documents directly" ON public.documents;
CREATE POLICY "Admins can insert documents directly"
    ON public.documents FOR INSERT TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

DROP POLICY IF EXISTS "Admins can delete documents directly" ON public.documents;
CREATE POLICY "Admins can delete documents directly"
    ON public.documents FOR DELETE TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

INSERT INTO storage.buckets (id, name, public, file_size_limit)
VALUES ('course-documents', 'course-documents', false, 52428800)
ON CONFLICT (id) DO UPDATE SET file_size_limit = 52428800;

DROP POLICY IF EXISTS "Admins can upload course documents" ON storage.objects;
CREATE POLICY "Admins can upload course documents"
    ON storage.objects FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'course-documents'
        AND EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

DROP POLICY IF EXISTS "Admins can update course documents" ON storage.objects;
CREATE POLICY "Admins can update course documents"
    ON storage.objects FOR UPDATE TO authenticated
    USING (
        bucket_id = 'course-documents'
        AND EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    )
    WITH CHECK (
        bucket_id = 'course-documents'
        AND EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

DROP POLICY IF EXISTS "Admins can update/delete course documents" ON storage.objects;
CREATE POLICY "Admins can update/delete course documents"
    ON storage.objects FOR DELETE TO authenticated
    USING (
        bucket_id = 'course-documents'
        AND EXISTS (
            SELECT 1 FROM public.user_roles ur
            WHERE ur.user_id = auth.uid()
              AND ur.role IN ('super_admin', 'admin', 'course_manager', 'moderator', 'support_staff')
        )
    );

DROP POLICY IF EXISTS "Authenticated users can read course documents" ON storage.objects;
CREATE POLICY "Authenticated users can read course documents"
    ON storage.objects FOR SELECT TO authenticated
    USING (bucket_id = 'course-documents');
