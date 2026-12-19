-- =============================================================================
-- WarungKa Migration 014: Complete User Addresses + Landmark + GPS Coordinates
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.user_addresses (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    label text NOT NULL DEFAULT 'Rumah',
    recipient_name text NOT NULL,
    phone text NOT NULL,
    province text NOT NULL DEFAULT '',
    city text NOT NULL DEFAULT '',
    district text NOT NULL DEFAULT '',
    subdistrict text NOT NULL DEFAULT '',
    postal_code text NOT NULL DEFAULT '',
    full_address text NOT NULL,
    landmark text NOT NULL DEFAULT '',
    latitude double precision NOT NULL DEFAULT 0,
    longitude double precision NOT NULL DEFAULT 0,
    is_default boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE public.user_addresses
    ADD COLUMN IF NOT EXISTS province text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS city text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS district text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS subdistrict text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS postal_code text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS landmark text NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS latitude double precision NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS longitude double precision NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS is_default boolean NOT NULL DEFAULT false;

CREATE INDEX IF NOT EXISTS idx_user_addresses_user ON public.user_addresses(user_id, is_default DESC, created_at DESC);

ALTER TABLE public.user_addresses ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "user_addresses_owner_all" ON public.user_addresses;
CREATE POLICY "user_addresses_owner_all"
    ON public.user_addresses FOR ALL
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

NOTIFY pgrst, 'reload schema';
