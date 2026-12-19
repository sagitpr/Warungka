-- =============================================================================
-- WarungKa Migration 019: Ensure shop_members can UPDATE/DELETE public.products
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "products_public_select" ON public.products;
CREATE POLICY "products_public_select"
    ON public.products FOR SELECT TO anon, authenticated
    USING (
        status = 'ACTIVE'
        OR EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = products.shop_id
              AND sm.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "products_member_insert" ON public.products;
CREATE POLICY "products_member_insert"
    ON public.products FOR INSERT TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = products.shop_id
              AND sm.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "products_member_update" ON public.products;
CREATE POLICY "products_member_update"
    ON public.products FOR UPDATE TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = products.shop_id
              AND sm.user_id = auth.uid()
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = products.shop_id
              AND sm.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "products_member_delete" ON public.products;
CREATE POLICY "products_member_delete"
    ON public.products FOR DELETE TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = products.shop_id
              AND sm.user_id = auth.uid()
        )
    );

NOTIFY pgrst, 'reload schema';
