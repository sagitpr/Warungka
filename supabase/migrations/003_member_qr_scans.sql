-- WarungKa Migration 003: Member QR Scans & Atomic Koin Kriya Redemption
-- Idempotent migration for Supabase Postgres

CREATE TABLE IF NOT EXISTS public.member_qr_scans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    member_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    member_code TEXT NOT NULL,
    action_type TEXT NOT NULL CHECK (action_type IN ('VISIT_COINS', 'ORDER_PICKUP')),
    order_id UUID REFERENCES public.orders(id) ON DELETE SET NULL,
    coins_awarded INTEGER NOT NULL DEFAULT 0 CHECK (coins_awarded >= 0),
    idempotency_key TEXT NOT NULL UNIQUE,
    scanned_by UUID NOT NULL REFERENCES auth.users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_member_qr_scans_shop_created
    ON public.member_qr_scans(shop_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_member_qr_scans_cooldown
    ON public.member_qr_scans(shop_id, member_code, action_type, created_at DESC);

ALTER TABLE public.member_qr_scans ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "member_qr_scans_select_shop_member" ON public.member_qr_scans;
CREATE POLICY "member_qr_scans_select_shop_member"
    ON public.member_qr_scans FOR SELECT
    USING (
        EXISTS (
            SELECT 1
            FROM public.shop_members sm
            WHERE sm.shop_id = member_qr_scans.shop_id
              AND sm.user_id = auth.uid()
        )
        OR auth.uid() = member_user_id
    );

-- Optional coins ledger table if not created yet
CREATE TABLE IF NOT EXISTS public.member_coin_ledger (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    member_code TEXT NOT NULL,
    member_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    delta_coins INTEGER NOT NULL,
    reason TEXT NOT NULL,
    reference_id TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.member_coin_ledger ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "member_coin_ledger_select_owner" ON public.member_coin_ledger;
CREATE POLICY "member_coin_ledger_select_owner"
    ON public.member_coin_ledger FOR SELECT
    USING (auth.uid() = member_user_id);

-- Atomic RPC called exclusively by Vercel API (service_role)
CREATE OR REPLACE FUNCTION public.redeem_member_qr_atomic(
    p_shop_id UUID,
    p_member_code TEXT,
    p_action_type TEXT,
    p_order_id UUID,
    p_coins_awarded INTEGER,
    p_idempotency_key TEXT,
    p_scanned_by UUID,
    p_cooldown_minutes INTEGER DEFAULT 10
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_existing public.member_qr_scans%ROWTYPE;
    v_recent_visit public.member_qr_scans%ROWTYPE;
    v_inserted public.member_qr_scans%ROWTYPE;
    v_coins INTEGER := GREATEST(0, COALESCE(p_coins_awarded, 0));
BEGIN
    IF p_action_type NOT IN ('VISIT_COINS', 'ORDER_PICKUP') THEN
        RAISE EXCEPTION 'Invalid action_type: %', p_action_type;
    END IF;

    -- 1. Idempotency check (exact duplicate request)
    SELECT * INTO v_existing
    FROM public.member_qr_scans
    WHERE idempotency_key = p_idempotency_key
    LIMIT 1;

    IF FOUND THEN
        RETURN jsonb_build_object(
            'status', 'DUPLICATE',
            'scan', to_jsonb(v_existing)
        );
    END IF;

    -- 2. Cooldown guard for VISIT_COINS to prevent rapid double-awarding
    IF p_action_type = 'VISIT_COINS' AND p_cooldown_minutes > 0 THEN
        SELECT * INTO v_recent_visit
        FROM public.member_qr_scans
        WHERE shop_id = p_shop_id
          AND UPPER(member_code) = UPPER(p_member_code)
          AND action_type = 'VISIT_COINS'
          AND created_at >= NOW() - make_interval(mins => p_cooldown_minutes)
        ORDER BY created_at DESC
        LIMIT 1;

        IF FOUND THEN
            RETURN jsonb_build_object(
                'status', 'COOLDOWN',
                'last_scan_at', v_recent_visit.created_at,
                'coins_awarded', 0
            );
        END IF;
    END IF;

    -- 3. Insert scan record
    INSERT INTO public.member_qr_scans (
        shop_id,
        member_code,
        action_type,
        order_id,
        coins_awarded,
        idempotency_key,
        scanned_by
    )
    VALUES (
        p_shop_id,
        UPPER(TRIM(p_member_code)),
        p_action_type,
        p_order_id,
        CASE WHEN p_action_type = 'VISIT_COINS' THEN v_coins ELSE 0 END,
        p_idempotency_key,
        p_scanned_by
    )
    RETURNING * INTO v_inserted;

    -- 4. Atomic coin ledger update for VISIT_COINS
    IF p_action_type = 'VISIT_COINS' AND v_coins > 0 THEN
        INSERT INTO public.member_coin_ledger (member_code, delta_coins, reason, reference_id)
        VALUES (
            UPPER(TRIM(p_member_code)),
            v_coins,
            'Kunjungan Galeri QR Member',
            v_inserted.id::text
        );
    END IF;

    -- 5. Confirm pickup order if action_type = ORDER_PICKUP
    IF p_action_type = 'ORDER_PICKUP' AND p_order_id IS NOT NULL THEN
        UPDATE public.orders
        SET status = 'TO_REVIEW',
            updated_at = NOW()
        WHERE id = p_order_id
          AND shop_id = p_shop_id
          AND status IN ('PACKED', 'SHIPPED');
    END IF;

    RETURN jsonb_build_object(
        'status', 'OK',
        'scan', to_jsonb(v_inserted)
    );
END;
$$;
