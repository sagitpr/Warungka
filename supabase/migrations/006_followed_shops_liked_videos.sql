-- =============================================================================
-- WarungKa Migration 006: Shop Followers & Video Likes + RLS + Realtime
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.shop_followers (
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (shop_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_shop_followers_user ON public.shop_followers(user_id, created_at DESC);

ALTER TABLE public.shop_followers ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "shop_followers_select_own" ON public.shop_followers;
CREATE POLICY "shop_followers_select_own"
    ON public.shop_followers FOR SELECT
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "shop_followers_insert_own" ON public.shop_followers;
CREATE POLICY "shop_followers_insert_own"
    ON public.shop_followers FOR INSERT
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "shop_followers_delete_own" ON public.shop_followers;
CREATE POLICY "shop_followers_delete_own"
    ON public.shop_followers FOR DELETE
    USING (auth.uid() = user_id);

CREATE OR REPLACE FUNCTION public.sync_shop_follower_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.shops
        SET follower_count = follower_count + 1
        WHERE id = NEW.shop_id;
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.shops
        SET follower_count = GREATEST(0, follower_count - 1)
        WHERE id = OLD.shop_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_shop_follower_count ON public.shop_followers;
CREATE TRIGGER trg_sync_shop_follower_count
    AFTER INSERT OR DELETE ON public.shop_followers
    FOR EACH ROW EXECUTE FUNCTION public.sync_shop_follower_count();

-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.video_likes (
    video_id uuid NOT NULL REFERENCES public.seller_videos(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (video_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_video_likes_user ON public.video_likes(user_id, created_at DESC);

ALTER TABLE public.video_likes ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "video_likes_select_own" ON public.video_likes;
CREATE POLICY "video_likes_select_own"
    ON public.video_likes FOR SELECT
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "video_likes_insert_own" ON public.video_likes;
CREATE POLICY "video_likes_insert_own"
    ON public.video_likes FOR INSERT
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "video_likes_delete_own" ON public.video_likes;
CREATE POLICY "video_likes_delete_own"
    ON public.video_likes FOR DELETE
    USING (auth.uid() = user_id);

-- -----------------------------------------------------------------------------
-- Enable Supabase Realtime on shop_followers & video_likes
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime'
          AND schemaname = 'public'
          AND tablename = 'shop_followers'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.shop_followers;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime'
          AND schemaname = 'public'
          AND tablename = 'video_likes'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.video_likes;
    END IF;
END $$;
