-- WarungKa Migration 004: Idempotent Payment Confirmation & Escrow Credit RPC
-- Safe & idempotent for Supabase Postgres (called exclusively by Vercel API / webhooks via service_role)

CREATE OR REPLACE FUNCTION public.confirm_payment_and_escrow(
    p_payment_attempt_id UUID,
    p_idempotency_key TEXT,
    p_provider_name TEXT,
    p_external_ref TEXT,
    p_payload_json JSONB DEFAULT '{}'::jsonb
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_attempt public.payment_attempts%ROWTYPE;
    v_order public.orders%ROWTYPE;
    v_existing_event public.webhooks_events%ROWTYPE;
BEGIN
    -- 1. Idempotency check on webhooks_events
    SELECT * INTO v_existing_event
    FROM public.webhooks_events
    WHERE idempotency_key = p_idempotency_key
    LIMIT 1;

    IF FOUND THEN
        RETURN jsonb_build_object(
            'status', 'DUPLICATE',
            'idempotency_key', p_idempotency_key
        );
    END IF;

    -- 2. Lock payment_attempt row
    SELECT * INTO v_attempt
    FROM public.payment_attempts
    WHERE id = p_payment_attempt_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'payment_attempt not found: %', p_payment_attempt_id;
    END IF;

    -- Record webhook event idempotently
    INSERT INTO public.webhooks_events (
        provider_name,
        external_ref,
        status,
        idempotency_key,
        payload_json,
        paid_at
    ) VALUES (
        p_provider_name,
        p_external_ref,
        'PAID',
        p_idempotency_key,
        COALESCE(p_payload_json, '{}'::jsonb),
        NOW()
    );

    -- If already marked PAID, do not double-credit escrow
    IF v_attempt.status = 'PAID' THEN
        RETURN jsonb_build_object(
            'status', 'ALREADY_PAID',
            'payment_attempt_id', v_attempt.id
        );
    END IF;

    -- 3. Mark payment attempt PAID
    UPDATE public.payment_attempts
    SET status = 'PAID',
        external_ref = COALESCE(NULLIF(p_external_ref, ''), external_ref),
        paid_at = NOW(),
        updated_at = NOW()
    WHERE id = v_attempt.id;

    -- 4. Lock order and transition UNPAID -> PACKED
    SELECT * INTO v_order
    FROM public.orders
    WHERE id = v_attempt.order_id
    FOR UPDATE;

    IF FOUND AND v_order.status = 'UNPAID' THEN
        UPDATE public.orders
        SET status = 'PACKED',
            updated_at = NOW()
        WHERE id = v_order.id;

        -- 5. Credit shop escrow pending_idr atomically
        INSERT INTO public.wallet_accounts (shop_id, available_idr, pending_idr)
        VALUES (v_order.shop_id, 0, 0)
        ON CONFLICT (shop_id) DO NOTHING;

        UPDATE public.wallet_accounts
        SET pending_idr = pending_idr + v_order.total_idr,
            updated_at = NOW()
        WHERE shop_id = v_order.shop_id;

        INSERT INTO public.wallet_ledger (
            shop_id,
            entry_type,
            amount_idr,
            reference_id
        ) VALUES (
            v_order.shop_id,
            'ESCROW_HOLD',
            v_order.total_idr,
            v_order.id::text
        );
    END IF;

    RETURN jsonb_build_object(
        'status', 'OK',
        'payment_attempt_id', v_attempt.id,
        'order_id', v_attempt.order_id
    );
END;
$$;
