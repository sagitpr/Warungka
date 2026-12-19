-- =============================================================================
-- WarungKa Migration 017: Allow Authenticated Chat/Order Peers to Read Profile Avatars
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS avatar_url text DEFAULT '',
    ADD COLUMN IF NOT EXISTS avatar_path text DEFAULT '';

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "profiles_authenticated_read_basic" ON public.profiles;
CREATE POLICY "profiles_authenticated_read_basic"
    ON public.profiles FOR SELECT TO authenticated
    USING (true);

-- Ensure avatars storage bucket is publicly readable for Glide image loading
INSERT INTO storage.buckets (id, name, public)
VALUES ('avatars', 'avatars', true)
ON CONFLICT (id) DO UPDATE SET public = true;

DROP POLICY IF EXISTS "avatars_public_select" ON storage.objects;
CREATE POLICY "avatars_public_select"
    ON storage.objects FOR SELECT TO public
    USING (bucket_id = 'avatars');

DROP POLICY IF EXISTS "avatars_auth_insert" ON storage.objects;
CREATE POLICY "avatars_auth_insert"
    ON storage.objects FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'avatars');

DROP POLICY IF EXISTS "avatars_auth_update" ON storage.objects;
CREATE POLICY "avatars_auth_update"
    ON storage.objects FOR UPDATE TO authenticated
    USING (bucket_id = 'avatars')
    WITH CHECK (bucket_id = 'avatars');

NOTIFY pgrst, 'reload schema';
