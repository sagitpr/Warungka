-- =============================================================================
-- WarungKa Migration 015: Buyer Wallets, Transactions Ledger & Atomic RPC
-- Target: Supabase Postgres 15+ (Idempotent)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.wallets (
    user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    balance_idr bigint NOT NULL DEFAULT 0 CHECK (balance_idr >= 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.wallet_transactions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    tx_type text NOT NULL CHECK (tx_type IN ('CREDIT', 'DEBIT')),
    amount_idr bigint NOT NULL CHECK (amount_idr > 0),
    balance_after_idr bigint NOT NULL DEFAULT 0,
    title text NOT NULL,
    reference_id text NOT NULL DEFAULT '',
    idempotency_key text NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_wallet_transactions_user
    ON public.wallet_transactions(user_id, created_at DESC);

ALTER TABLE public.wallets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_transactions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "wallets_owner_select" ON public.wallets;
CREATE POLICY "wallets_owner_select"
    ON public.wallets FOR SELECT TO authenticated
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "wallet_transactions_owner_select" ON public.wallet_transactions;
CREATE POLICY "wallet_transactions_owner_select"
    ON public.wallet_transactions FOR SELECT TO authenticated
    USING (auth.uid() = user_id);

CREATE OR REPLACE FUNCTION public.apply_wallet_entry_atomic(
    p_user_id uuid,
    p_tx_type text,
    p_amount_idr bigint,
    p_title text,
    p_reference_id text DEFAULT '',
    p_idempotency_key text DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_wallet public.wallets%ROWTYPE;
    v_existing public.wallet_transactions%ROWTYPE;
    v_new_balance bigint;
    v_type text := UPPER(TRIM(p_tx_type));
    v_key text := COALESCE(NULLIF(TRIM(p_idempotency_key), ''), gen_random_uuid()::text);
BEGIN
    IF p_user_id IS NULL THEN
        RAISE EXCEPTION 'User tidak terautentikasi';
    END IF;
    IF v_type NOT IN ('CREDIT', 'DEBIT') THEN
        RAISE EXCEPTION 'Tipe transaksi harus CREDIT atau DEBIT';
    END IF;
    IF p_amount_idr IS NULL OR p_amount_idr <= 0 THEN
        RAISE EXCEPTION 'Nominal transaksi harus lebih dari 0';
    END IF;

    -- Idempotency replay check
    SELECT * INTO v_existing
    FROM public.wallet_transactions
    WHERE idempotency_key = v_key;

    IF FOUND THEN
        SELECT * INTO v_wallet FROM public.wallets WHERE user_id = p_user_id;
        RETURN jsonb_build_object(
            'status', 'REPLAY',
            'balance_idr', COALESCE(v_wallet.balance_idr, v_existing.balance_after_idr),
            'tx_id', v_existing.id
        );
    END IF;

    INSERT INTO public.wallets (user_id, balance_idr)
    VALUES (p_user_id, 0)
    ON CONFLICT (user_id) DO NOTHING;

    SELECT * INTO v_wallet
    FROM public.wallets
    WHERE user_id = p_user_id
    FOR UPDATE;

    IF v_type = 'DEBIT' THEN
        IF v_wallet.balance_idr < p_amount_idr THEN
            RAISE EXCEPTION 'Saldo WarungKa tidak mencukupi (tersedia Rp %, dibutuhkan Rp %)',
                v_wallet.balance_idr, p_amount_idr;
        END IF;
        v_new_balance := v_wallet.balance_idr - p_amount_idr;
    ELSE
        v_new_balance := v_wallet.balance_idr + p_amount_idr;
    END IF;

    UPDATE public.wallets
    SET balance_idr = v_new_balance,
        updated_at = now()
    WHERE user_id = p_user_id;

    INSERT INTO public.wallet_transactions (
        user_id, tx_type, amount_idr, balance_after_idr, title, reference_id, idempotency_key
    ) VALUES (
        p_user_id, v_type, p_amount_idr, v_new_balance,
        COALESCE(NULLIF(TRIM(p_title), ''), CASE WHEN v_type = 'CREDIT' THEN 'Isi Saldo' ELSE 'Pembayaran' END),
        COALESCE(p_reference_id, ''),
        v_key
    );

    RETURN jsonb_build_object(
        'status', 'OK',
        'balance_idr', v_new_balance
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.apply_wallet_entry_atomic(uuid, text, bigint, text, text, text)
    TO authenticated, service_role;

NOTIFY pgrst, 'reload schema';
