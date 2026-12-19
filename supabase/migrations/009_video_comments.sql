-- =============================================================================
-- WarungKa Migration 009: Video Comments Table & RLS
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.video_comments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    video_id uuid NOT NULL REFERENCES public.seller_videos(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    author_name text NOT NULL DEFAULT 'Sobat Kriya',
    body text NOT NULL CHECK (char_length(trim(body)) >= 1),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_video_comments_video ON public.video_comments(video_id, created_at ASC);

ALTER TABLE public.video_comments ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "video_comments_select_public" ON public.video_comments;
CREATE POLICY "video_comments_select_public"
    ON public.video_comments FOR SELECT
    USING (true);

DROP POLICY IF EXISTS "video_comments_insert_auth" ON public.video_comments;
CREATE POLICY "video_comments_insert_auth"
    ON public.video_comments FOR INSERT
    TO authenticated
    WITH CHECK (user_id = auth.uid());
