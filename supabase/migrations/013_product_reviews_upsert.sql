-- =============================================================================
-- WarungKa Migration 013: Product Reviews (Upsert per Buyer) & Product Questions
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.product_reviews (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id uuid NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    buyer_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    buyer_name text NOT NULL DEFAULT 'Sobat Kriya',
    rating numeric(2,1) NOT NULL CHECK (rating >= 1 AND rating <= 5),
    comment text NOT NULL DEFAULT '',
    seller_reply text DEFAULT '',
    seller_replied_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_product_reviews_product_buyer UNIQUE (product_id, buyer_id)
);

ALTER TABLE public.product_reviews
    ADD COLUMN IF NOT EXISTS buyer_name text NOT NULL DEFAULT 'Sobat Kriya',
    ADD COLUMN IF NOT EXISTS seller_reply text DEFAULT '',
    ADD COLUMN IF NOT EXISTS updated_at timestamptz NOT NULL DEFAULT now();

CREATE INDEX IF NOT EXISTS idx_product_reviews_product ON public.product_reviews(product_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_product_reviews_shop ON public.product_reviews(shop_id, created_at DESC);

ALTER TABLE public.product_reviews ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "product_reviews_select_public" ON public.product_reviews;
CREATE POLICY "product_reviews_select_public"
    ON public.product_reviews FOR SELECT USING (true);

DROP POLICY IF EXISTS "product_reviews_insert_own" ON public.product_reviews;
CREATE POLICY "product_reviews_insert_own"
    ON public.product_reviews FOR INSERT TO authenticated WITH CHECK (auth.uid() = buyer_id);

DROP POLICY IF EXISTS "product_reviews_update_own_or_seller" ON public.product_reviews;
CREATE POLICY "product_reviews_update_own_or_seller"
    ON public.product_reviews FOR UPDATE TO authenticated
    USING (
        auth.uid() = buyer_id
        OR EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = product_reviews.shop_id AND sm.user_id = auth.uid()
        )
    )
    WITH CHECK (
        auth.uid() = buyer_id
        OR EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = product_reviews.shop_id AND sm.user_id = auth.uid()
        )
    );

-- Product Questions (Diskusi Produk)
CREATE TABLE IF NOT EXISTS public.product_questions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id uuid NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    user_name text NOT NULL DEFAULT 'Sobat Kriya',
    is_seller boolean NOT NULL DEFAULT false,
    body text NOT NULL CHECK (char_length(trim(body)) >= 1),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_product_questions_product ON public.product_questions(product_id, created_at ASC);

ALTER TABLE public.product_questions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "product_questions_select_public" ON public.product_questions;
CREATE POLICY "product_questions_select_public"
    ON public.product_questions FOR SELECT USING (true);

DROP POLICY IF EXISTS "product_questions_insert_auth" ON public.product_questions;
CREATE POLICY "product_questions_insert_auth"
    ON public.product_questions FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

NOTIFY pgrst, 'reload schema';
