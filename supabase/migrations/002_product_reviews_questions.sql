-- WarungKa Migration 002: Verified Product Reviews & Public Product Questions (Q&A)
-- Idempotent migration for Supabase Postgres

-- 1. Ensure rating aggregation columns exist on products and shops
ALTER TABLE IF EXISTS public.products
    ADD COLUMN IF NOT EXISTS rating_avg NUMERIC(3,2) DEFAULT 0,
    ADD COLUMN IF NOT EXISTS review_count INTEGER DEFAULT 0;

ALTER TABLE IF EXISTS public.shops
    ADD COLUMN IF NOT EXISTS rating_avg NUMERIC(3,2) DEFAULT 0,
    ADD COLUMN IF NOT EXISTS review_count INTEGER DEFAULT 0;

-- 2. Verified Product Reviews (linked to COMPLETED orders)
CREATE TABLE IF NOT EXISTS public.product_reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id UUID NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
    shop_id UUID NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    order_id UUID NOT NULL REFERENCES public.orders(id) ON DELETE CASCADE,
    buyer_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment TEXT NOT NULL DEFAULT '',
    photo_urls JSONB NOT NULL DEFAULT '[]'::jsonb,
    seller_reply TEXT,
    seller_replied_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_product_reviews_order_product_buyer UNIQUE (order_id, product_id, buyer_id)
);

CREATE INDEX IF NOT EXISTS idx_product_reviews_product ON public.product_reviews(product_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_product_reviews_shop ON public.product_reviews(shop_id, created_at DESC);

ALTER TABLE public.product_reviews ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "product_reviews_select_public" ON public.product_reviews;
CREATE POLICY "product_reviews_select_public"
    ON public.product_reviews FOR SELECT
    USING (true);

DROP POLICY IF EXISTS "product_reviews_insert_completed_buyer" ON public.product_reviews;
CREATE POLICY "product_reviews_insert_completed_buyer"
    ON public.product_reviews FOR INSERT
    WITH CHECK (
        auth.uid() = buyer_id
        AND EXISTS (
            SELECT 1
            FROM public.orders o
            JOIN public.order_items oi ON oi.order_id = o.id
            WHERE o.id = product_reviews.order_id
              AND o.buyer_id = auth.uid()
              AND o.status = 'COMPLETED'
              AND oi.product_id = product_reviews.product_id
        )
    );

DROP POLICY IF EXISTS "product_reviews_reply_shop_member" ON public.product_reviews;
CREATE POLICY "product_reviews_reply_shop_member"
    ON public.product_reviews FOR UPDATE
    USING (
        EXISTS (
            SELECT 1
            FROM public.shop_members sm
            WHERE sm.shop_id = product_reviews.shop_id
              AND sm.user_id = auth.uid()
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.shop_members sm
            WHERE sm.shop_id = product_reviews.shop_id
              AND sm.user_id = auth.uid()
        )
    );

-- 3. Public Product Questions / Comments (Q&A between buyers and seller)
CREATE TABLE IF NOT EXISTS public.product_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id UUID NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
    shop_id UUID NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    parent_id UUID REFERENCES public.product_questions(id) ON DELETE CASCADE,
    body TEXT NOT NULL CHECK (char_length(trim(body)) > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_product_questions_product ON public.product_questions(product_id, created_at ASC);

ALTER TABLE public.product_questions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "product_questions_select_public" ON public.product_questions;
CREATE POLICY "product_questions_select_public"
    ON public.product_questions FOR SELECT
    USING (true);

DROP POLICY IF EXISTS "product_questions_insert_auth" ON public.product_questions;
CREATE POLICY "product_questions_insert_auth"
    ON public.product_questions FOR INSERT
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "product_questions_delete_owner_or_shop" ON public.product_questions;
CREATE POLICY "product_questions_delete_owner_or_shop"
    ON public.product_questions FOR DELETE
    USING (
        auth.uid() = user_id
        OR EXISTS (
            SELECT 1
            FROM public.shop_members sm
            WHERE sm.shop_id = product_questions.shop_id
              AND sm.user_id = auth.uid()
        )
    );

-- 4. Rating aggregation trigger for products & shops
CREATE OR REPLACE FUNCTION public.sync_product_and_shop_ratings()
RETURNS TRIGGER AS $$
DECLARE
    v_product_id UUID;
    v_shop_id UUID;
BEGIN
    v_product_id := COALESCE(NEW.product_id, OLD.product_id);
    v_shop_id := COALESCE(NEW.shop_id, OLD.shop_id);

    UPDATE public.products p
    SET rating_avg = COALESCE((SELECT ROUND(AVG(r.rating)::numeric, 2) FROM public.product_reviews r WHERE r.product_id = v_product_id), 0),
        review_count = (SELECT COUNT(*) FROM public.product_reviews r WHERE r.product_id = v_product_id)
    WHERE p.id = v_product_id;

    UPDATE public.shops s
    SET rating_avg = COALESCE((SELECT ROUND(AVG(r.rating)::numeric, 2) FROM public.product_reviews r WHERE r.shop_id = v_shop_id), 0),
        review_count = (SELECT COUNT(*) FROM public.product_reviews r WHERE r.shop_id = v_shop_id)
    WHERE s.id = v_shop_id;

    RETURN NULL;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

DROP TRIGGER IF EXISTS trg_sync_product_shop_ratings ON public.product_reviews;
CREATE TRIGGER trg_sync_product_shop_ratings
    AFTER INSERT OR UPDATE OR DELETE ON public.product_reviews
    FOR EACH ROW EXECUTE FUNCTION public.sync_product_and_shop_ratings();

-- 5. Convenience view for Seller Dashboard "Ulasan" tab
CREATE OR REPLACE VIEW public.v_seller_product_reviews AS
SELECT
    r.id,
    r.product_id,
    p.title AS product_title,
    r.shop_id,
    r.order_id,
    r.buyer_id,
    r.rating,
    r.comment,
    r.photo_urls,
    r.seller_reply,
    r.seller_replied_at,
    r.created_at
FROM public.product_reviews r
JOIN public.products p ON p.id = r.product_id;
