-- =============================================================================
-- WarungKa Migration 010: Atomic Video View Counter RPC
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

CREATE OR REPLACE FUNCTION public.increment_video_views(p_video_id uuid)
RETURNS bigint
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_new_count bigint;
BEGIN
    UPDATE public.seller_videos
    SET views_count = COALESCE(views_count, 0) + 1
    WHERE id = p_video_id
    RETURNING views_count INTO v_new_count;

    RETURN COALESCE(v_new_count, 0);
END;
$$;

GRANT EXECUTE ON FUNCTION public.increment_video_views(uuid) TO anon, authenticated;
