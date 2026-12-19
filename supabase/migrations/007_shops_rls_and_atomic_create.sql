-- =============================================================================
-- WarungKa Migration 007: Audit & Fix RLS Policies for shops & shop_members
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

-- 1. Diagnostic Queries (run manually in SQL Editor to inspect columns & policies)
-- SELECT column_name, data_type, is_nullable, column_default
-- FROM information_schema.columns
-- WHERE table_schema = 'public' AND table_name IN ('shops', 'shop_members')
-- ORDER BY table_name, ordinal_position;
--
-- SELECT schemaname, tablename, policyname, roles, cmd, qual, with_check
-- FROM pg_policies
-- WHERE schemaname = 'public' AND tablename IN ('shops', 'shop_members')
-- ORDER BY tablename, policyname;

-- 2. Ensure RLS is enabled
ALTER TABLE public.shops ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_members ENABLE ROW LEVEL SECURITY;

-- 3. Policies for public.shops
DROP POLICY IF EXISTS "shops_select_public" ON public.shops;
CREATE POLICY "shops_select_public"
    ON public.shops FOR SELECT
    USING (true);

DROP POLICY IF EXISTS "shops_insert_authenticated" ON public.shops;
CREATE POLICY "shops_insert_authenticated"
    ON public.shops FOR INSERT
    TO authenticated
    WITH CHECK (true);

DROP POLICY IF EXISTS "shops_update_members" ON public.shops;
CREATE POLICY "shops_update_members"
    ON public.shops FOR UPDATE
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = id AND sm.user_id = auth.uid()
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = id AND sm.user_id = auth.uid()
        )
    );

-- 4. Policies for public.shop_members (fixes: new row violates RLS for shop_members)
DROP POLICY IF EXISTS "shop_members_select_own" ON public.shop_members;
CREATE POLICY "shop_members_select_own"
    ON public.shop_members FOR SELECT
    TO authenticated
    USING (user_id = auth.uid());

DROP POLICY IF EXISTS "shop_members_insert_owner" ON public.shop_members;
CREATE POLICY "shop_members_insert_owner"
    ON public.shop_members FOR INSERT
    TO authenticated
    WITH CHECK (user_id = auth.uid() AND role = 'owner');
