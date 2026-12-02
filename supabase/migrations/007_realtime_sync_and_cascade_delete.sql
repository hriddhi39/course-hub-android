-- Migration 007: Full Realtime Sync & Cascade Delete Cleanup
-- Run this in Supabase SQL Editor so Admin creates/edits/deletes sync instantly to Students
-- and deleted courses leave zero orphaned rows in the database.

-- 1. Enable Realtime publication & REPLICA IDENTITY FULL for instant DELETE/INSERT/UPDATE events
DO $$
DECLARE
  tbl text;
BEGIN
  FOREACH tbl IN ARRAY ARRAY[
    'courses',
    'course_subjects',
    'course_modules',
    'lessons',
    'enrollments',
    'documents',
    'announcements'
  ]
  LOOP
    EXECUTE format('ALTER TABLE public.%I REPLICA IDENTITY FULL;', tbl);
    IF NOT EXISTS (
      SELECT 1
      FROM pg_publication_tables
      WHERE pubname = 'supabase_realtime'
        AND schemaname = 'public'
        AND tablename = tbl
    ) THEN
      EXECUTE format('ALTER PUBLICATION supabase_realtime ADD TABLE public.%I;', tbl);
    END IF;
  END LOOP;
END $$;

-- 2. Enforce ON DELETE CASCADE on all foreign keys referencing public.courses(id)
DO $$
DECLARE
  r record;
BEGIN
  FOR r IN
    SELECT
      conrelid::regclass AS table_name,
      conname AS constraint_name,
      a.attname AS column_name
    FROM pg_constraint c
    JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY(c.conkey)
    WHERE c.contype = 'f'
      AND c.confrelid = 'public.courses'::regclass
      AND c.confdeltype <> 'c'
  LOOP
    EXECUTE format(
      'ALTER TABLE %s DROP CONSTRAINT %I, ADD CONSTRAINT %I FOREIGN KEY (%I) REFERENCES public.courses(id) ON DELETE CASCADE;',
      r.table_name, r.constraint_name, r.constraint_name, r.column_name
    );
  END LOOP;
END $$;
