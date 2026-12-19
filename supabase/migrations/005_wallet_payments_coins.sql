-- WarungKa Migration 005: User Payment Methods, Top-Up Attempts, and Member Coins Accounts
-- Idempotent migration for Supabase Postgres

-- 1. User Payment Methods
CREATE TABLE IF NOT EXISTS public.user_payment_methods (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    channel_code TEXT NOT NULL CHECK (channel_code IN ('QRIS', 'GOPAY', 'OVO', 'DANA', 'SHOPEEPAY', 'BANK')),
    display_name TEXT NOT NULL,
    account_masked TEXT NOT NULL DEFAULT '',
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    is_connected BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_payment_channel UNIQUE (user_id, channel_code)
);

ALTER TABLE public.user_payment_methods ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "user_payment_methods_owner_all" ON public.user_payment_methods;
CREATE POLICY "user_payment_methods_owner_all"
    ON public.user_payment_methods FOR ALL
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 2. Wallet Top-Up Attempts
CREATE TABLE IF NOT EXISTS public.wallet_topup_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    channel_code TEXT NOT NULL,
    amount_idr BIGINT NOT NULL CHECK (amount_idr >= 10000),
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'EXPIRED', 'FAILED')),
    payment_code TEXT NOT NULL,
    idempotency_key TEXT NOT NULL UNIQUE,
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.wallet_topup_attempts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "wallet_topup_owner_select" ON public.wallet_topup_attempts;
CREATE POLICY "wallet_topup_owner_select"
    ON public.wallet_topup_attempts FOR SELECT
    USING (auth.uid() = user_id);

-- 3. Member Coins Accounts (1:1 with auth.users)
CREATE TABLE IF NOT EXISTS public.member_coins_accounts (
    user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    balance INTEGER NOT NULL DEFAULT 0 CHECK (balance >= 0),
    last_checkin_date DATE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.member_coins_accounts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "member_coins_owner_select" ON public.member_coins_accounts;
CREATE POLICY "member_coins_owner_select"
    ON public.member_coins_accounts FOR SELECT
    USING (auth.uid() = user_id);

-- 4. Atomic Idempotent Daily Check-In RPC (1x per day)
CREATE OR REPLACE FUNCTION public.daily_checkin_coins_atomic(
    p_user_id UUID,
    p_reward INTEGER DEFAULT 50
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_today DATE := CURRENT_DATE;
    v_acc public.member_coins_accounts%ROWTYPE;
    v_reward INTEGER := GREATEST(1, COALESCE(p_reward, 50));
BEGIN
    INSERT INTO public.member_coins_accounts (user_id, balance, last_checkin_date)
    VALUES (p_user_id, 0, NULL)
    ON CONFLICT (user_id) DO NOTHING;

    SELECT * INTO v_acc
    FROM public.member_coins_accounts
    WHERE user_id = p_user_id
    FOR UPDATE;

    IF v_acc.last_checkin_date = v_today THEN
        RETURN jsonb_build_object(
            'status', 'ALREADY_CHECKED_IN',
            'balance', v_acc.balance
        );
    END IF;

    UPDATE public.member_coins_accounts
    SET balance = balance + v_reward,
        last_checkin_date = v_today,
        updated_at = NOW()
    WHERE user_id = p_user_id
    RETURNING * INTO v_acc;

    INSERT INTO public.member_coin_ledger (member_code, member_user_id, delta_coins, reason, reference_id)
    VALUES (
        'USER-' || LEFT(p_user_id::text, 8),
        p_user_id,
        v_reward,
        'Check-in Harian',
        'checkin-' || v_today::text
    );

    RETURN jsonb_build_object(
        'status', 'OK',
        'reward', v_reward,
        'balance', v_acc.balance
    );
END;
$$;
