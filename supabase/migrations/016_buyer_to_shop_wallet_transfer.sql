-- =============================================================================
-- WarungKa Migration 016: Atomic Buyer -> Shop Wallet Transfer & Escrow Ledger
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.shop_wallets (
    shop_id uuid PRIMARY KEY REFERENCES public.shops(id) ON DELETE CASCADE,
    balance_idr bigint NOT NULL DEFAULT 0 CHECK (balance_idr >= 0),
    pending_idr bigint NOT NULL DEFAULT 0 CHECK (pending_idr >= 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.shop_wallet_transactions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    order_id uuid NULL,
    tx_type text NOT NULL CHECK (tx_type IN ('CREDIT_PENDING', 'SETTLE', 'CREDIT_AVAILABLE', 'REFUND_DEBIT', 'PAYOUT_DEBIT')),
    amount_idr bigint NOT NULL CHECK (amount_idr > 0),
    title text NOT NULL,
    idempotency_key text NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_shop_wallet_tx_shop
    ON public.shop_wallet_transactions(shop_id, created_at DESC);

ALTER TABLE public.shop_wallets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_wallet_transactions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "shop_wallets_member_select" ON public.shop_wallets;
CREATE POLICY "shop_wallets_member_select"
    ON public.shop_wallets FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = shop_wallets.shop_id
              AND sm.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "shop_wallet_tx_member_select" ON public.shop_wallet_transactions;
CREATE POLICY "shop_wallet_tx_member_select"
    ON public.shop_wallet_transactions FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.shop_members sm
            WHERE sm.shop_id = shop_wallet_transactions.shop_id
              AND sm.user_id = auth.uid()
        )
    );

CREATE OR REPLACE FUNCTION public.checkout_wallet_to_shop_atomic(
    p_buyer_id uuid,
    p_shop_id uuid,
    p_order_id uuid,
    p_order_number text,
    p_total_idr bigint,
    p_seller_credit_idr bigint DEFAULT NULL,
    p_instant_settle boolean DEFAULT false,
    p_idempotency_key text DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_buyer_wallet public.wallets%ROWTYPE;
    v_shop_wallet public.shop_wallets%ROWTYPE;
    v_existing public.wallet_transactions%ROWTYPE;
    v_key text := COALESCE(NULLIF(TRIM(p_idempotency_key), ''), COALESCE(p_order_id::text, gen_random_uuid()::text));
    v_buyer_key text := 'buyer-pay-' || v_key;
    v_shop_key text := 'shop-credit-' || v_key;
    v_buyer_new_bal bigint;
    v_credit bigint := COALESCE(p_seller_credit_idr, p_total_idr);
BEGIN
    IF p_buyer_id IS NULL OR p_shop_id IS NULL THEN
        RAISE EXCEPTION 'buyer_id dan shop_id wajib diisi';
    END IF;
    IF p_total_idr IS NULL OR p_total_idr <= 0 THEN
        RAISE EXCEPTION 'Total pembayaran harus lebih dari 0';
    END IF;
    IF v_credit < 0 THEN
        v_credit := 0;
    END IF;

    -- Idempotent replay check
    SELECT * INTO v_existing
    FROM public.wallet_transactions
    WHERE idempotency_key = v_buyer_key;

    IF FOUND THEN
        SELECT * INTO v_buyer_wallet FROM public.wallets WHERE user_id = p_buyer_id;
        SELECT * INTO v_shop_wallet FROM public.shop_wallets WHERE shop_id = p_shop_id;
        RETURN jsonb_build_object(
            'status', 'REPLAY',
            'buyer_balance_idr', COALESCE(v_buyer_wallet.balance_idr, v_existing.balance_after_idr),
            'shop_balance_idr', COALESCE(v_shop_wallet.balance_idr, 0),
            'shop_pending_idr', COALESCE(v_shop_wallet.pending_idr, 0)
        );
    END IF;

    -- 1. Lock & debit buyer wallet
    INSERT INTO public.wallets (user_id, balance_idr)
    VALUES (p_buyer_id, 0)
    ON CONFLICT (user_id) DO NOTHING;

    SELECT * INTO v_buyer_wallet
    FROM public.wallets
    WHERE user_id = p_buyer_id
    FOR UPDATE;

    IF v_buyer_wallet.balance_idr < p_total_idr THEN
        RAISE EXCEPTION 'Saldo WarungKa tidak mencukupi (tersedia Rp %, dibutuhkan Rp %)',
            v_buyer_wallet.balance_idr, p_total_idr;
    END IF;

    v_buyer_new_bal := v_buyer_wallet.balance_idr - p_total_idr;

    UPDATE public.wallets
    SET balance_idr = v_buyer_new_bal,
        updated_at = now()
    WHERE user_id = p_buyer_id;

    INSERT INTO public.wallet_transactions (
        user_id, tx_type, amount_idr, balance_after_idr, title, reference_id, idempotency_key
    ) VALUES (
        p_buyer_id,
        'DEBIT',
        p_total_idr,
        v_buyer_new_bal,
        'Bayar Pesanan ' || COALESCE(NULLIF(TRIM(p_order_number), ''), COALESCE(p_order_id::text, '')),
        COALESCE(p_order_id::text, ''),
        v_buyer_key
    );

    -- 2. Lock & credit shop wallet (pending_idr or instant balance_idr)
    INSERT INTO public.shop_wallets (shop_id, balance_idr, pending_idr)
    VALUES (p_shop_id, 0, 0)
    ON CONFLICT (shop_id) DO NOTHING;

    SELECT * INTO v_shop_wallet
    FROM public.shop_wallets
    WHERE shop_id = p_shop_id
    FOR UPDATE;

    IF v_credit > 0 THEN
        IF p_instant_settle THEN
            UPDATE public.shop_wallets
            SET balance_idr = balance_idr + v_credit,
                updated_at = now()
            WHERE shop_id = p_shop_id
            RETURNING * INTO v_shop_wallet;

            INSERT INTO public.shop_wallet_transactions (
                shop_id, order_id, tx_type, amount_idr, title, idempotency_key
            ) VALUES (
                p_shop_id,
                p_order_id,
                'CREDIT_AVAILABLE',
                v_credit,
                'Pembayaran Pesanan ' || COALESCE(NULLIF(TRIM(p_order_number), ''), ''),
                v_shop_key
            )
            ON CONFLICT (idempotency_key) DO NOTHING;
        ELSE
            UPDATE public.shop_wallets
            SET pending_idr = pending_idr + v_credit,
                updated_at = now()
            WHERE shop_id = p_shop_id
            RETURNING * INTO v_shop_wallet;

            INSERT INTO public.shop_wallet_transactions (
                shop_id, order_id, tx_type, amount_idr, title, idempotency_key
            ) VALUES (
                p_shop_id,
                p_order_id,
                'CREDIT_PENDING',
                v_credit,
                'Escrow Pesanan ' || COALESCE(NULLIF(TRIM(p_order_number), ''), ''),
                v_shop_key
            )
            ON CONFLICT (idempotency_key) DO NOTHING;
        END IF;
    END IF;

    RETURN jsonb_build_object(
        'status', 'OK',
        'buyer_balance_idr', v_buyer_new_bal,
        'shop_balance_idr', v_shop_wallet.balance_idr,
        'shop_pending_idr', v_shop_wallet.pending_idr
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.settle_shop_escrow_atomic(
    p_shop_id uuid,
    p_order_id uuid,
    p_order_number text,
    p_amount_idr bigint
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_shop_wallet public.shop_wallets%ROWTYPE;
    v_key text := 'shop-settle-' || COALESCE(p_order_id::text, gen_random_uuid()::text);
    v_move bigint;
BEGIN
    IF p_shop_id IS NULL OR p_amount_idr IS NULL OR p_amount_idr <= 0 THEN
        RETURN jsonb_build_object('status', 'SKIPPED');
    END IF;

    IF EXISTS (SELECT 1 FROM public.shop_wallet_transactions WHERE idempotency_key = v_key) THEN
        SELECT * INTO v_shop_wallet FROM public.shop_wallets WHERE shop_id = p_shop_id;
        RETURN jsonb_build_object(
            'status', 'REPLAY',
            'shop_balance_idr', COALESCE(v_shop_wallet.balance_idr, 0),
            'shop_pending_idr', COALESCE(v_shop_wallet.pending_idr, 0)
        );
    END IF;

    INSERT INTO public.shop_wallets (shop_id, balance_idr, pending_idr)
    VALUES (p_shop_id, 0, 0)
    ON CONFLICT (shop_id) DO NOTHING;

    SELECT * INTO v_shop_wallet
    FROM public.shop_wallets
    WHERE shop_id = p_shop_id
    FOR UPDATE;

    v_move := LEAST(v_shop_wallet.pending_idr, p_amount_idr);

    UPDATE public.shop_wallets
    SET pending_idr = GREATEST(0, pending_idr - v_move),
        balance_idr = balance_idr + p_amount_idr,
        updated_at = now()
    WHERE shop_id = p_shop_id
    RETURNING * INTO v_shop_wallet;

    INSERT INTO public.shop_wallet_transactions (
        shop_id, order_id, tx_type, amount_idr, title, idempotency_key
    ) VALUES (
        p_shop_id,
        p_order_id,
        'SETTLE',
        p_amount_idr,
        'Pencairan Pesanan ' || COALESCE(NULLIF(TRIM(p_order_number), ''), ''),
        v_key
    );

    RETURN jsonb_build_object(
        'status', 'OK',
        'shop_balance_idr', v_shop_wallet.balance_idr,
        'shop_pending_idr', v_shop_wallet.pending_idr
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.checkout_wallet_to_shop_atomic(uuid, uuid, uuid, text, bigint, bigint, boolean, text)
    TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.settle_shop_escrow_atomic(uuid, uuid, text, bigint)
    TO authenticated, service_role;

NOTIFY pgrst, 'reload schema';
