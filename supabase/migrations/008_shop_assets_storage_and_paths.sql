-- =============================================================================
-- WarungKa Migration 008: Shop Avatar/Banner Columns & shop-assets Storage RLS
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

ALTER TABLE public.shops
    ADD COLUMN IF NOT EXISTS avatar_path text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS banner_path text NOT NULL DEFAULT '';

-- Ensure shop-assets bucket exists and is public for storefront rendering
INSERT INTO storage.buckets (id, name, public)
VALUES ('shop-assets', 'shop-assets', true)
ON CONFLICT (id) DO UPDATE SET public = true;

-- Storage RLS policies for bucket 'shop-assets'
DROP POLICY IF EXISTS "shop_assets_public_select" ON storage.objects;
CREATE POLICY "shop_assets_public_select"
    ON storage.objects FOR SELECT
    USING (bucket_id = 'shop-assets');

DROP POLICY IF EXISTS "shop_assets_auth_insert" ON storage.objects;
CREATE POLICY "shop_assets_auth_insert"
    ON storage.objects FOR INSERT
    TO authenticated
    WITH CHECK (bucket_id = 'shop-assets');

DROP POLICY IF EXISTS "shop_assets_auth_update" ON storage.objects;
CREATE POLICY "shop_assets_auth_update"
    ON storage.objects FOR UPDATE
    TO authenticated
    USING (bucket_id = 'shop-assets')
    WITH CHECK (bucket_id = 'shop-assets');
