-- =============================================================================
-- WarungKa Migration 011: Store Vouchers & Buyer Claimed Vouchers (Realtime)
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.store_vouchers (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    code text NOT NULL,
    title text NOT NULL,
    discount_idr bigint NOT NULL CHECK (discount_idr > 0),
    min_spend_idr bigint NOT NULL DEFAULT 0 CHECK (min_spend_idr >= 0),
    quota integer NOT NULL DEFAULT 50 CHECK (quota >= 1),
    used_count integer NOT NULL DEFAULT 0 CHECK (used_count >= 0),
    category text NOT NULL DEFAULT 'Voucher Toko',
    is_active boolean NOT NULL DEFAULT true,
    expires_at timestamptz NOT NULL DEFAULT (now() + interval '30 days'),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_store_vouchers_shop_code UNIQUE (shop_id, code)
);

-- Ensure columns exist even if store_vouchers was created by an earlier migration
ALTER TABLE public.store_vouchers
    ADD COLUMN IF NOT EXISTS min_spend_idr bigint NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS quota integer NOT NULL DEFAULT 50,
    ADD COLUMN IF NOT EXISTS used_count integer NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS category text NOT NULL DEFAULT 'Voucher Toko',
    ADD COLUMN IF NOT EXISTS is_active boolean NOT NULL DEFAULT true,
    ADD COLUMN IF NOT EXISTS expires_at timestamptz NULL DEFAULT (now() + interval '30 days');

CREATE INDEX IF NOT EXISTS idx_store_vouchers_shop ON public.store_vouchers(shop_id, is_active);
CREATE INDEX IF NOT EXISTS idx_store_vouchers_active ON public.store_vouchers(is_active, created_at DESC);

ALTER TABLE public.store_vouchers ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "store_vouchers_select_public_or_member" ON public.store_vouchers;
CREATE POLICY "store_vouchers_select_public_or_member"
    ON public.store_vouchers FOR SELECT
    USING (
        is_active = true
        OR EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = store_vouchers.shop_id AND sm.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "store_vouchers_insert_member" ON public.store_vouchers;
CREATE POLICY "store_vouchers_insert_member"
    ON public.store_vouchers FOR INSERT
    TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = store_vouchers.shop_id AND sm.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "store_vouchers_update_member" ON public.store_vouchers;
CREATE POLICY "store_vouchers_update_member"
    ON public.store_vouchers FOR UPDATE
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = store_vouchers.shop_id AND sm.user_id = auth.uid()
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = store_vouchers.shop_id AND sm.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "store_vouchers_delete_member" ON public.store_vouchers;
CREATE POLICY "store_vouchers_delete_member"
    ON public.store_vouchers FOR DELETE
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = store_vouchers.shop_id AND sm.user_id = auth.uid()
        )
    );

-- Buyer claimed vouchers
CREATE TABLE IF NOT EXISTS public.user_vouchers (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    voucher_id uuid NOT NULL REFERENCES public.store_vouchers(id) ON DELETE CASCADE,
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    code text NOT NULL,
    title text NOT NULL,
    discount_idr bigint NOT NULL CHECK (discount_idr > 0),
    min_spend_idr bigint NOT NULL DEFAULT 0,
    category text NOT NULL DEFAULT 'Voucher Toko',
    is_used boolean NOT NULL DEFAULT false,
    expires_at timestamptz NOT NULL DEFAULT (now() + interval '30 days'),
    claimed_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_vouchers_user_voucher UNIQUE (user_id, voucher_id)
);

CREATE INDEX IF NOT EXISTS idx_user_vouchers_user ON public.user_vouchers(user_id, is_used, claimed_at DESC);

ALTER TABLE public.user_vouchers ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "user_vouchers_owner_select" ON public.user_vouchers;
CREATE POLICY "user_vouchers_owner_select"
    ON public.user_vouchers FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "user_vouchers_owner_insert" ON public.user_vouchers;
CREATE POLICY "user_vouchers_owner_insert"
    ON public.user_vouchers FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "user_vouchers_owner_update" ON public.user_vouchers;
CREATE POLICY "user_vouchers_owner_update"
    ON public.user_vouchers FOR UPDATE
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- Atomic RPC for Buyer claiming a store voucher
CREATE OR REPLACE FUNCTION public.claim_store_voucher_atomic(p_voucher_id uuid)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id uuid := auth.uid();
    v_voucher public.store_vouchers%ROWTYPE;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Autentikasi diperlukan untuk mengklaim voucher';
    END IF;

    SELECT * INTO v_voucher
    FROM public.store_vouchers
    WHERE id = p_voucher_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Voucher tidak ditemukan';
    END IF;

    IF EXISTS (
        SELECT 1 FROM public.user_vouchers
        WHERE user_id = v_user_id AND voucher_id = p_voucher_id
    ) THEN
        RETURN jsonb_build_object(
            'status', 'ALREADY_CLAIMED',
            'used_count', v_voucher.used_count,
            'quota', v_voucher.quota
        );
    END IF;

    IF NOT v_voucher.is_active THEN
        RAISE EXCEPTION 'Voucher sudah tidak aktif';
    END IF;

    IF v_voucher.expires_at <= now() THEN
        RAISE EXCEPTION 'Voucher sudah kedaluwarsa';
    END IF;

    IF v_voucher.used_count >= v_voucher.quota THEN
        RAISE EXCEPTION 'Kuota voucher sudah habis';
    END IF;

    INSERT INTO public.user_vouchers (
        user_id, voucher_id, shop_id, code, title,
        discount_idr, min_spend_idr, category, is_used, expires_at
    ) VALUES (
        v_user_id, v_voucher.id, v_voucher.shop_id, v_voucher.code, v_voucher.title,
        v_voucher.discount_idr, v_voucher.min_spend_idr, v_voucher.category, false, v_voucher.expires_at
    );

    UPDATE public.store_vouchers
    SET used_count = used_count + 1
    WHERE id = p_voucher_id
    RETURNING * INTO v_voucher;

    RETURN jsonb_build_object(
        'status', 'OK',
        'used_count', v_voucher.used_count,
        'quota', v_voucher.quota
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.claim_store_voucher_atomic(uuid) TO authenticated;

-- Refresh PostgREST schema cache immediately
NOTIFY pgrst, 'reload schema';
