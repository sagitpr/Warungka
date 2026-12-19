-- =============================================================================
-- WarungKa Migration 018: Single-Transaction Order + Wallet Debit + Shop Credit
-- Target: Supabase Postgres 15+ (Idempotent)
-- Ensures stock & order are NEVER committed if buyer wallet debit fails.
-- =============================================================================

CREATE OR REPLACE FUNCTION public.checkout_order_with_wallet_atomic(
    p_buyer_id uuid,
    p_shop_id uuid,
    p_fulfillment_type text,
    p_items jsonb,
    p_shipping_idr bigint DEFAULT 0,
    p_discount_idr bigint DEFAULT 0,
    p_delivery_address text DEFAULT '',
    p_idempotency_key text DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_order jsonb;
    v_order_id uuid;
    v_order_number text;
    v_total_idr bigint;
    v_wallet_res jsonb;
    v_updated_order jsonb;
BEGIN
    -- 1. Create order & reserve stock inside this same transaction
    v_order := public.checkout_order_atomic(
        p_buyer_id,
        p_shop_id,
        p_fulfillment_type,
        p_items,
        COALESCE(p_shipping_idr, 0),
        COALESCE(p_discount_idr, 0),
        COALESCE(p_delivery_address, '')
    );

    v_order_id := (v_order->>'id')::uuid;
    v_order_number := COALESCE(v_order->>'order_number', v_order_id::text);
    v_total_idr := GREATEST(0, ROUND((v_order->>'total_idr')::numeric)::bigint);

    -- 2. Atomically debit buyer wallet & credit shop pending escrow (if total > 0)
    -- Any exception here automatically rolls back step 1 (order + stock)!
    IF v_total_idr > 0 THEN
        v_wallet_res := public.checkout_wallet_to_shop_atomic(
            p_buyer_id,
            p_shop_id,
            v_order_id,
            v_order_number,
            v_total_idr,
            v_total_idr,
            false,
            COALESCE(NULLIF(TRIM(p_idempotency_key), ''), v_order_id::text)
        );
    ELSE
        SELECT jsonb_build_object(
            'buyer_balance_idr', COALESCE((SELECT balance_idr FROM public.wallets WHERE user_id = p_buyer_id), 0),
            'shop_balance_idr', COALESCE((SELECT balance_idr FROM public.shop_wallets WHERE shop_id = p_shop_id), 0),
            'shop_pending_idr', COALESCE((SELECT pending_idr FROM public.shop_wallets WHERE shop_id = p_shop_id), 0)
        ) INTO v_wallet_res;
    END IF;

    -- 3. Mark order PAID
    UPDATE public.orders
    SET status = 'PAID',
        payment_method = 'Saldo WarungKa',
        updated_at = now()
    WHERE id = v_order_id;

    SELECT to_jsonb(o.*) INTO v_updated_order
    FROM public.orders o
    WHERE o.id = v_order_id;

    RETURN jsonb_build_object(
        'status', 'ok',
        'wallet_debited', true,
        'order', v_updated_order,
        'buyer_balance_idr', COALESCE((v_wallet_res->>'buyer_balance_idr')::bigint, 0),
        'seller_credited_idr', v_total_idr,
        'shop_balance_idr', COALESCE((v_wallet_res->>'shop_balance_idr')::bigint, 0),
        'shop_pending_idr', COALESCE((v_wallet_res->>'shop_pending_idr')::bigint, 0)
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.checkout_order_with_wallet_atomic(uuid, uuid, text, jsonb, bigint, bigint, text, text)
    TO authenticated, service_role;

NOTIFY pgrst, 'reload schema';
