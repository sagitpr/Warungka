-- =============================================================================
-- WarungKa Migration 012: Video Likes & Comments Counters + Triggers + Follow RLS
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

ALTER TABLE public.seller_videos
    ADD COLUMN IF NOT EXISTS likes_count integer NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS comments_count integer NOT NULL DEFAULT 0;

-- Backfill existing counts from video_likes and video_comments
UPDATE public.seller_videos sv
SET likes_count = COALESCE((
    SELECT COUNT(*)::integer FROM public.video_likes vl WHERE vl.video_id = sv.id
), 0),
comments_count = COALESCE((
    SELECT COUNT(*)::integer FROM public.video_comments vc WHERE vc.video_id = sv.id
), 0);

-- Trigger function to keep seller_videos.likes_count synced
CREATE OR REPLACE FUNCTION public.sync_video_likes_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_vid uuid := COALESCE(NEW.video_id, OLD.video_id);
BEGIN
    UPDATE public.seller_videos
    SET likes_count = (SELECT COUNT(*)::integer FROM public.video_likes WHERE video_id = v_vid)
    WHERE id = v_vid;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_video_likes_count ON public.video_likes;
CREATE TRIGGER trg_sync_video_likes_count
    AFTER INSERT OR DELETE ON public.video_likes
    FOR EACH ROW EXECUTE FUNCTION public.sync_video_likes_count();

-- Trigger function to keep seller_videos.comments_count synced
CREATE OR REPLACE FUNCTION public.sync_video_comments_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_vid uuid := COALESCE(NEW.video_id, OLD.video_id);
BEGIN
    UPDATE public.seller_videos
    SET comments_count = (SELECT COUNT(*)::integer FROM public.video_comments WHERE video_id = v_vid)
    WHERE id = v_vid;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_video_comments_count ON public.video_comments;
CREATE TRIGGER trg_sync_video_comments_count
    AFTER INSERT OR DELETE ON public.video_comments
    FOR EACH ROW EXECUTE FUNCTION public.sync_video_comments_count();

-- Ensure public read on video_likes so aggregate counts are visible to all buyers
ALTER TABLE public.video_likes ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "video_likes_select_public" ON public.video_likes;
CREATE POLICY "video_likes_select_public"
    ON public.video_likes FOR SELECT USING (true);

DROP POLICY IF EXISTS "video_likes_insert_auth" ON public.video_likes;
CREATE POLICY "video_likes_insert_auth"
    ON public.video_likes FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "video_likes_delete_auth" ON public.video_likes;
CREATE POLICY "video_likes_delete_auth"
    ON public.video_likes FOR DELETE TO authenticated USING (auth.uid() = user_id);

-- Ensure shop_followers RLS allows authenticated users to follow/unfollow
ALTER TABLE public.shop_followers ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "shop_followers_select_own" ON public.shop_followers;
CREATE POLICY "shop_followers_select_own"
    ON public.shop_followers FOR SELECT TO authenticated USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "shop_followers_insert_own" ON public.shop_followers;
CREATE POLICY "shop_followers_insert_own"
    ON public.shop_followers FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "shop_followers_delete_own" ON public.shop_followers;
CREATE POLICY "shop_followers_delete_own"
    ON public.shop_followers FOR DELETE TO authenticated USING (auth.uid() = user_id);

NOTIFY pgrst, 'reload schema';
