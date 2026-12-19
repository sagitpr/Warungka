-- =============================================================================
-- WarungKa Hyper-Local Marketplace Schema, RLS Policies, Storage & Atomic RPCs
-- Target: Supabase Postgres 15+
-- Notes: Idempotent (safe to re-run). NO Midtrans-specific columns.
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- -----------------------------------------------------------------------------
-- 1. Core Tables
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.shops (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name text NOT NULL CHECK (char_length(trim(name)) >= 2),
    category text NOT NULL DEFAULT 'Kriya Lokal',
    description text NOT NULL DEFAULT '',
    address text NOT NULL DEFAULT '',
    lat double precision,
    lng double precision,
    delivery_radius_km numeric(6,2) NOT NULL DEFAULT 5.00 CHECK (delivery_radius_km >= 0),
    open_hours text NOT NULL DEFAULT '08:00 - 20:00',
    is_open boolean NOT NULL DEFAULT true,
    rating_avg numeric(3,2) NOT NULL DEFAULT 0.00 CHECK (rating_avg >= 0 AND rating_avg <= 5),
    follower_count integer NOT NULL DEFAULT 0 CHECK (follower_count >= 0),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.shop_members (
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    role text NOT NULL CHECK (role IN ('owner', 'staff')),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (shop_id, user_id)
);

CREATE TABLE IF NOT EXISTS public.products (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    title text NOT NULL CHECK (char_length(trim(title)) >= 2),
    sku text,
    description text NOT NULL DEFAULT '',
    price_idr bigint NOT NULL CHECK (price_idr >= 100),
    stock integer NOT NULL DEFAULT 0 CHECK (stock >= 0),
    low_stock_threshold integer NOT NULL DEFAULT 5 CHECK (low_stock_threshold >= 0),
    is_consignment boolean NOT NULL DEFAULT false,
    consignment_fee_pct numeric(5,2) NOT NULL DEFAULT 0.00
        CHECK (consignment_fee_pct >= 0 AND consignment_fee_pct <= 100),
    image_path text,
    status text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ARCHIVED', 'DRAFT')),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (shop_id, sku)
);

CREATE INDEX IF NOT EXISTS idx_products_shop_status ON public.products(shop_id, status);
CREATE INDEX IF NOT EXISTS idx_products_consignment ON public.products(shop_id, is_consignment);

CREATE TABLE IF NOT EXISTS public.seller_videos (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    title text NOT NULL CHECK (char_length(trim(title)) >= 1),
    caption text NOT NULL DEFAULT '',
    video_path text NOT NULL,
    thumbnail_path text,
    status text NOT NULL DEFAULT 'PROCESSING' CHECK (status IN ('PROCESSING', 'PUBLISHED', 'HIDDEN')),
    views_count bigint NOT NULL DEFAULT 0 CHECK (views_count >= 0),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_seller_videos_shop_status ON public.seller_videos(shop_id, status);

CREATE TABLE IF NOT EXISTS public.video_products (
    video_id uuid NOT NULL REFERENCES public.seller_videos(id) ON DELETE CASCADE,
    product_id uuid NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
    PRIMARY KEY (video_id, product_id)
);

CREATE TABLE IF NOT EXISTS public.orders (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number text NOT NULL UNIQUE,
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE RESTRICT,
    buyer_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE RESTRICT,
    fulfillment_type text NOT NULL CHECK (fulfillment_type IN ('PICKUP', 'DELIVERY')),
    status text NOT NULL DEFAULT 'UNPAID'
        CHECK (status IN ('UNPAID', 'PAID', 'PACKING', 'READY_FOR_PICKUP', 'SHIPPED', 'COMPLETED', 'CANCELLED', 'REFUNDED')),
    subtotal_idr bigint NOT NULL DEFAULT 0 CHECK (subtotal_idr >= 0),
    shipping_idr bigint NOT NULL DEFAULT 0 CHECK (shipping_idr >= 0),
    discount_idr bigint NOT NULL DEFAULT 0 CHECK (discount_idr >= 0),
    total_idr bigint NOT NULL CHECK (total_idr >= 0),
    delivery_address text NOT NULL DEFAULT '',
    tracking_number text,
    pickup_code text,
    handover_proof_path text,
    cancel_reason text,
    escrow_released_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_orders_shop_status ON public.orders(shop_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_orders_buyer ON public.orders(buyer_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.order_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id uuid NOT NULL REFERENCES public.orders(id) ON DELETE CASCADE,
    product_id uuid REFERENCES public.products(id) ON DELETE SET NULL,
    title_snapshot text NOT NULL,
    sku_snapshot text,
    unit_price_idr bigint NOT NULL CHECK (unit_price_idr >= 0),
    quantity integer NOT NULL CHECK (quantity > 0),
    line_total_idr bigint NOT NULL CHECK (line_total_idr >= 0),
    is_consignment_snapshot boolean NOT NULL DEFAULT false,
    consignment_fee_pct_snapshot numeric(5,2) NOT NULL DEFAULT 0.00
);

CREATE INDEX IF NOT EXISTS idx_order_items_order ON public.order_items(order_id);

CREATE TABLE IF NOT EXISTS public.payment_attempts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id uuid NOT NULL REFERENCES public.orders(id) ON DELETE CASCADE,
    provider_name text NOT NULL,
    external_ref text NOT NULL,
    amount_idr bigint NOT NULL CHECK (amount_idr >= 0),
    status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'EXPIRED', 'REFUNDED')),
    idempotency_key text NOT NULL UNIQUE,
    checkout_url text,
    qr_string text,
    payload_json jsonb NOT NULL DEFAULT '{}'::jsonb,
    paid_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_attempts_provider_ref
    ON public.payment_attempts(provider_name, external_ref);

CREATE TABLE IF NOT EXISTS public.webhooks_events (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider_name text NOT NULL,
    external_ref text,
    idempotency_key text NOT NULL UNIQUE,
    status text NOT NULL DEFAULT 'RECEIVED' CHECK (status IN ('RECEIVED', 'PROCESSED', 'IGNORED', 'FAILED')),
    payload_json jsonb NOT NULL,
    error_message text,
    received_at timestamptz NOT NULL DEFAULT now(),
    processed_at timestamptz
);

CREATE TABLE IF NOT EXISTS public.wallet_accounts (
    shop_id uuid PRIMARY KEY REFERENCES public.shops(id) ON DELETE CASCADE,
    available_idr bigint NOT NULL DEFAULT 0 CHECK (available_idr >= 0),
    pending_idr bigint NOT NULL DEFAULT 0 CHECK (pending_idr >= 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.wallet_ledger (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    entry_type text NOT NULL CHECK (entry_type IN (
        'ESCROW_HOLD',
        'ESCROW_RELEASE',
        'CONSIGNMENT_FEE',
        'PAYOUT_DEBIT',
        'PAYOUT_REVERSAL',
        'REFUND_DEBIT'
    )),
    amount_idr bigint NOT NULL,
    reference_id text NOT NULL,
    note text NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_wallet_ledger_idempotent
    ON public.wallet_ledger(shop_id, entry_type, reference_id);
CREATE INDEX IF NOT EXISTS idx_wallet_ledger_shop_created
    ON public.wallet_ledger(shop_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.shop_reviews (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    order_id uuid REFERENCES public.orders(id) ON DELETE SET NULL,
    buyer_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    rating integer NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment text NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.shop_chats (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    buyer_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    order_id uuid REFERENCES public.orders(id) ON DELETE SET NULL,
    last_message_at timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (shop_id, buyer_id, order_id)
);

CREATE TABLE IF NOT EXISTS public.chat_messages (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    chat_id uuid NOT NULL REFERENCES public.shop_chats(id) ON DELETE CASCADE,
    shop_id uuid NOT NULL REFERENCES public.shops(id) ON DELETE CASCADE,
    buyer_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    order_id uuid REFERENCES public.orders(id) ON DELETE SET NULL,
    sender_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    sender_role text NOT NULL CHECK (sender_role IN ('buyer', 'seller', 'system')),
    body text NOT NULL CHECK (char_length(trim(body)) >= 1),
    read_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_chat_messages_chat_created
    ON public.chat_messages(chat_id, created_at ASC);

-- -----------------------------------------------------------------------------
-- 2. Helper Functions for RLS
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.is_shop_member(p_shop_id uuid, p_user_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.shop_members sm
        WHERE sm.shop_id = p_shop_id AND sm.user_id = p_user_id
    );
$$;

CREATE OR REPLACE FUNCTION public.is_shop_owner(p_shop_id uuid, p_user_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.shop_members sm
        WHERE sm.shop_id = p_shop_id AND sm.user_id = p_user_id AND sm.role = 'owner'
    );
$$;

-- Auto-create wallet_accounts row when a new shop is created
CREATE OR REPLACE FUNCTION public.ensure_shop_wallet()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    INSERT INTO public.wallet_accounts (shop_id, available_idr, pending_idr)
    VALUES (NEW.id, 0, 0)
    ON CONFLICT (shop_id) DO NOTHING;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_shops_ensure_wallet ON public.shops;
CREATE TRIGGER trg_shops_ensure_wallet
    AFTER INSERT ON public.shops
    FOR EACH ROW EXECUTE FUNCTION public.ensure_shop_wallet();

-- -----------------------------------------------------------------------------
-- 3. Row-Level Security (RLS)
-- -----------------------------------------------------------------------------

ALTER TABLE public.shops ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.seller_videos ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.video_products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.orders ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.order_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payment_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.webhooks_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_chats ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.chat_messages ENABLE ROW LEVEL SECURITY;

-- shops: authenticated buyers & public read; members can update shop settings
DROP POLICY IF EXISTS shops_read_all ON public.shops;
CREATE POLICY shops_read_all ON public.shops
    FOR SELECT USING (true);

DROP POLICY IF EXISTS shops_update_member ON public.shops;
CREATE POLICY shops_update_member ON public.shops
    FOR UPDATE USING (public.is_shop_member(id, auth.uid()))
    WITH CHECK (public.is_shop_member(id, auth.uid()));

-- shop_members: user can ONLY see their own memberships (prevents leaking staff lists)
DROP POLICY IF EXISTS shop_members_read_self ON public.shop_members;
CREATE POLICY shop_members_read_self ON public.shop_members
    FOR SELECT USING (user_id = auth.uid() OR public.is_shop_owner(shop_id, auth.uid()));

DROP POLICY IF EXISTS shop_members_owner_manage ON public.shop_members;
CREATE POLICY shop_members_owner_manage ON public.shop_members
    FOR ALL USING (public.is_shop_owner(shop_id, auth.uid()))
    WITH CHECK (public.is_shop_owner(shop_id, auth.uid()));

-- products: public sees ACTIVE; members see & manage all products for their shop
DROP POLICY IF EXISTS products_read_active_or_member ON public.products;
CREATE POLICY products_read_active_or_member ON public.products
    FOR SELECT USING (status = 'ACTIVE' OR public.is_shop_member(shop_id, auth.uid()));

DROP POLICY IF EXISTS products_write_member ON public.products;
CREATE POLICY products_write_member ON public.products
    FOR ALL USING (public.is_shop_member(shop_id, auth.uid()))
    WITH CHECK (public.is_shop_member(shop_id, auth.uid()));

-- seller_videos: public sees PUBLISHED; members see & manage all their shop videos
DROP POLICY IF EXISTS videos_read_published_or_member ON public.seller_videos;
CREATE POLICY videos_read_published_or_member ON public.seller_videos
    FOR SELECT USING (status = 'PUBLISHED' OR public.is_shop_member(shop_id, auth.uid()));

DROP POLICY IF EXISTS videos_write_member ON public.seller_videos;
CREATE POLICY videos_write_member ON public.seller_videos
    FOR ALL USING (public.is_shop_member(shop_id, auth.uid()))
    WITH CHECK (public.is_shop_member(shop_id, auth.uid()));

-- video_products: readable with video, writable by shop member
DROP POLICY IF EXISTS video_products_read ON public.video_products;
CREATE POLICY video_products_read ON public.video_products
    FOR SELECT USING (
        EXISTS (
            SELECT 1 FROM public.seller_videos v
            WHERE v.id = video_id AND (v.status = 'PUBLISHED' OR public.is_shop_member(v.shop_id, auth.uid()))
        )
    );

DROP POLICY IF EXISTS video_products_write_member ON public.video_products;
CREATE POLICY video_products_write_member ON public.video_products
    FOR ALL USING (
        EXISTS (
            SELECT 1 FROM public.seller_videos v
            WHERE v.id = video_id AND public.is_shop_member(v.shop_id, auth.uid())
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.seller_videos v
            WHERE v.id = video_id AND public.is_shop_member(v.shop_id, auth.uid())
        )
    );

-- orders: buyer or shop member can READ; mutations go strictly through Vercel/RPC (service_role)
DROP POLICY IF EXISTS orders_read_participant ON public.orders;
CREATE POLICY orders_read_participant ON public.orders
    FOR SELECT USING (buyer_id = auth.uid() OR public.is_shop_member(shop_id, auth.uid()));

DROP POLICY IF EXISTS order_items_read_participant ON public.order_items;
CREATE POLICY order_items_read_participant ON public.order_items
    FOR SELECT USING (
        EXISTS (
            SELECT 1 FROM public.orders o
            WHERE o.id = order_id AND (o.buyer_id = auth.uid() OR public.is_shop_member(o.shop_id, auth.uid()))
        )
    );

-- payment_attempts: readable by order participant; writes locked to service_role
DROP POLICY IF EXISTS payment_attempts_read_participant ON public.payment_attempts;
CREATE POLICY payment_attempts_read_participant ON public.payment_attempts
    FOR SELECT USING (
        EXISTS (
            SELECT 1 FROM public.orders o
            WHERE o.id = order_id AND (o.buyer_id = auth.uid() OR public.is_shop_member(o.shop_id, auth.uid()))
        )
    );

-- webhooks_events: NO client access (service_role only)
DROP POLICY IF EXISTS webhooks_events_deny_clients ON public.webhooks_events;
CREATE POLICY webhooks_events_deny_clients ON public.webhooks_events
    FOR ALL USING (false) WITH CHECK (false);

-- wallet_accounts & wallet_ledger: readable by shop member; writes locked to service_role/RPC
DROP POLICY IF EXISTS wallet_accounts_read_member ON public.wallet_accounts;
CREATE POLICY wallet_accounts_read_member ON public.wallet_accounts
    FOR SELECT USING (public.is_shop_member(shop_id, auth.uid()));

DROP POLICY IF EXISTS wallet_ledger_read_member ON public.wallet_ledger;
CREATE POLICY wallet_ledger_read_member ON public.wallet_ledger
    FOR SELECT USING (public.is_shop_member(shop_id, auth.uid()));

-- reviews: public read; authenticated buyer creates own review
DROP POLICY IF EXISTS reviews_read_all ON public.shop_reviews;
CREATE POLICY reviews_read_all ON public.shop_reviews
    FOR SELECT USING (true);

DROP POLICY IF EXISTS reviews_insert_buyer ON public.shop_reviews;
CREATE POLICY reviews_insert_buyer ON public.shop_reviews
    FOR INSERT WITH CHECK (buyer_id = auth.uid());

-- shop_chats & chat_messages: buyer or shop member only
DROP POLICY IF EXISTS chats_participant_all ON public.shop_chats;
CREATE POLICY chats_participant_all ON public.shop_chats
    FOR ALL USING (buyer_id = auth.uid() OR public.is_shop_member(shop_id, auth.uid()))
    WITH CHECK (buyer_id = auth.uid() OR public.is_shop_member(shop_id, auth.uid()));

DROP POLICY IF EXISTS chat_messages_read_participant ON public.chat_messages;
CREATE POLICY chat_messages_read_participant ON public.chat_messages
    FOR SELECT USING (buyer_id = auth.uid() OR public.is_shop_member(shop_id, auth.uid()));

DROP POLICY IF EXISTS chat_messages_insert_participant ON public.chat_messages;
CREATE POLICY chat_messages_insert_participant ON public.chat_messages
    FOR INSERT WITH CHECK (
        sender_id = auth.uid()
        AND (
            (sender_role = 'buyer' AND buyer_id = auth.uid())
            OR (sender_role = 'seller' AND public.is_shop_member(shop_id, auth.uid()))
        )
    );

-- -----------------------------------------------------------------------------
-- 4. Atomic Postgres RPC Functions
-- -----------------------------------------------------------------------------

-- Atomic checkout: validates shop open, locks product rows (FOR UPDATE),
-- checks & decrements stock, computes authoritative prices, creates order + order_items.
CREATE OR REPLACE FUNCTION public.checkout_order_atomic(
    p_buyer_id uuid,
    p_shop_id uuid,
    p_fulfillment_type text,
    p_items jsonb,
    p_shipping_idr bigint,
    p_discount_idr bigint,
    p_delivery_address text
)
RETURNS public.orders
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_shop public.shops%ROWTYPE;
    v_order public.orders%ROWTYPE;
    v_item jsonb;
    v_prod public.products%ROWTYPE;
    v_qty integer;
    v_subtotal bigint := 0;
    v_line_total bigint;
    v_total bigint;
    v_order_number text;
    v_pickup_code text;
BEGIN
    IF p_fulfillment_type NOT IN ('PICKUP', 'DELIVERY') THEN
        RAISE EXCEPTION 'Invalid fulfillment_type: %', p_fulfillment_type;
    END IF;
    IF p_items IS NULL OR jsonb_array_length(p_items) = 0 THEN
        RAISE EXCEPTION 'Order items cannot be empty';
    END IF;

    SELECT * INTO v_shop FROM public.shops WHERE id = p_shop_id FOR SHARE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Shop not found';
    END IF;
    IF NOT v_shop.is_open THEN
        RAISE EXCEPTION 'Shop is currently closed';
    END IF;

    -- Pass 1: Lock rows and verify stock + active status
    FOR v_item IN SELECT * FROM jsonb_array_elements(p_items)
    LOOP
        v_qty := COALESCE((v_item->>'quantity')::integer, 0);
        IF v_qty <= 0 THEN
            RAISE EXCEPTION 'Item quantity must be positive';
        END IF;

        SELECT * INTO v_prod
        FROM public.products
        WHERE id = (v_item->>'product_id')::uuid AND shop_id = p_shop_id
        FOR UPDATE;

        IF NOT FOUND OR v_prod.status <> 'ACTIVE' THEN
            RAISE EXCEPTION 'Product unavailable: %', (v_item->>'product_id');
        END IF;
        IF v_prod.stock < v_qty THEN
            RAISE EXCEPTION 'Insufficient stock for product % (available: %)', v_prod.title, v_prod.stock;
        END IF;

        v_subtotal := v_subtotal + (v_prod.price_idr * v_qty);
    END LOOP;

    v_total := GREATEST(0, v_subtotal + GREATEST(0, p_shipping_idr) - GREATEST(0, p_discount_idr));
    v_order_number := 'WRK-' || to_char(now(), 'YYYYMMDDHH24MISS') || '-' || substr(gen_random_uuid()::text, 1, 6);
    v_pickup_code := CASE WHEN p_fulfillment_type = 'PICKUP'
        THEN lpad((floor(random() * 1000000))::int::text, 6, '0')
        ELSE NULL END;

    INSERT INTO public.orders (
        order_number, shop_id, buyer_id, fulfillment_type, status,
        subtotal_idr, shipping_idr, discount_idr, total_idr,
        delivery_address, pickup_code
    ) VALUES (
        v_order_number, p_shop_id, p_buyer_id, p_fulfillment_type, 'UNPAID',
        v_subtotal, GREATEST(0, p_shipping_idr), GREATEST(0, p_discount_idr), v_total,
        COALESCE(p_delivery_address, ''), v_pickup_code
    ) RETURNING * INTO v_order;

    -- Pass 2: Decrement stock & insert snapshot order_items
    FOR v_item IN SELECT * FROM jsonb_array_elements(p_items)
    LOOP
        v_qty := (v_item->>'quantity')::integer;
        SELECT * INTO v_prod FROM public.products WHERE id = (v_item->>'product_id')::uuid;
        v_line_total := v_prod.price_idr * v_qty;

        UPDATE public.products
        SET stock = stock - v_qty, updated_at = now()
        WHERE id = v_prod.id;

        INSERT INTO public.order_items (
            order_id, product_id, title_snapshot, sku_snapshot,
            unit_price_idr, quantity, line_total_idr,
            is_consignment_snapshot, consignment_fee_pct_snapshot
        ) VALUES (
            v_order.id, v_prod.id, v_prod.title, v_prod.sku,
            v_prod.price_idr, v_qty, v_line_total,
            v_prod.is_consignment, v_prod.consignment_fee_pct
        );
    END LOOP;

    RETURN v_order;
END;
$$;

-- Atomic escrow release: moves pending_idr -> available_idr, deducts consignment fee if applicable,
-- idempotent via escrow_released_at and wallet_ledger unique index.
CREATE OR REPLACE FUNCTION public.release_order_escrow(p_order_id uuid)
RETURNS public.wallet_accounts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_order public.orders%ROWTYPE;
    v_wallet public.wallet_accounts%ROWTYPE;
    v_consignment_fee bigint := 0;
    v_net_release bigint;
BEGIN
    SELECT * INTO v_order FROM public.orders WHERE id = p_order_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Order not found';
    END IF;
    IF v_order.status <> 'COMPLETED' THEN
        RAISE EXCEPTION 'Order must be COMPLETED before releasing escrow (current: %)', v_order.status;
    END IF;
    IF v_order.escrow_released_at IS NOT NULL THEN
        SELECT * INTO v_wallet FROM public.wallet_accounts WHERE shop_id = v_order.shop_id;
        RETURN v_wallet;
    END IF;

    SELECT COALESCE(ROUND(SUM(
        CASE WHEN is_consignment_snapshot
            THEN line_total_idr * (consignment_fee_pct_snapshot / 100.0)
            ELSE 0 END
    )), 0)::bigint
    INTO v_consignment_fee
    FROM public.order_items
    WHERE order_id = v_order.id;

    v_net_release := GREATEST(0, v_order.total_idr - v_consignment_fee);

    INSERT INTO public.wallet_accounts (shop_id, available_idr, pending_idr)
    VALUES (v_order.shop_id, 0, 0)
    ON CONFLICT (shop_id) DO NOTHING;

    UPDATE public.wallet_accounts
    SET pending_idr = GREATEST(0, pending_idr - v_order.total_idr),
        available_idr = available_idr + v_net_release,
        updated_at = now()
    WHERE shop_id = v_order.shop_id
    RETURNING * INTO v_wallet;

    INSERT INTO public.wallet_ledger (shop_id, entry_type, amount_idr, reference_id, note)
    VALUES (v_order.shop_id, 'ESCROW_RELEASE', v_net_release, v_order.id::text,
            'Pelepasan dana pesanan ' || v_order.order_number)
    ON CONFLICT (shop_id, entry_type, reference_id) DO NOTHING;

    IF v_consignment_fee > 0 THEN
        INSERT INTO public.wallet_ledger (shop_id, entry_type, amount_idr, reference_id, note)
        VALUES (v_order.shop_id, 'CONSIGNMENT_FEE', -v_consignment_fee, v_order.id::text,
                'Biaya titipan warga pesanan ' || v_order.order_number)
        ON CONFLICT (shop_id, entry_type, reference_id) DO NOTHING;
    END IF;

    UPDATE public.orders
    SET escrow_released_at = now(), updated_at = now()
    WHERE id = v_order.id;

    RETURN v_wallet;
END;
$$;

-- Atomic payout debit: prevents double-spending via FOR UPDATE lock on wallet_accounts.
CREATE OR REPLACE FUNCTION public.request_payout_atomic(
    p_shop_id uuid,
    p_amount_idr bigint,
    p_reference_id text,
    p_destination text
)
RETURNS public.wallet_accounts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_wallet public.wallet_accounts%ROWTYPE;
BEGIN
    IF p_amount_idr IS NULL OR p_amount_idr < 10000 THEN
        RAISE EXCEPTION 'Minimum payout is Rp 10.000';
    END IF;

    SELECT * INTO v_wallet FROM public.wallet_accounts WHERE shop_id = p_shop_id FOR UPDATE;
    IF NOT FOUND OR v_wallet.available_idr < p_amount_idr THEN
        RAISE EXCEPTION 'Insufficient available balance';
    END IF;

    UPDATE public.wallet_accounts
    SET available_idr = available_idr - p_amount_idr,
        updated_at = now()
    WHERE shop_id = p_shop_id
    RETURNING * INTO v_wallet;

    INSERT INTO public.wallet_ledger (shop_id, entry_type, amount_idr, reference_id, note)
    VALUES (p_shop_id, 'PAYOUT_DEBIT', -p_amount_idr, p_reference_id,
            'Pencairan saldo ke ' || COALESCE(p_destination, 'Rekening'));

    RETURN v_wallet;
END;
$$;

-- Lock down privileged RPCs from anonymous/direct client execution
REVOKE ALL ON FUNCTION public.checkout_order_atomic(uuid, uuid, text, jsonb, bigint, bigint, text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.release_order_escrow(uuid) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.request_payout_atomic(uuid, bigint, text, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.checkout_order_atomic(uuid, uuid, text, jsonb, bigint, bigint, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.release_order_escrow(uuid) TO service_role;
GRANT EXECUTE ON FUNCTION public.request_payout_atomic(uuid, bigint, text, text) TO service_role;

-- -----------------------------------------------------------------------------
-- 5. Storage Buckets & Policies (seller-videos & video-thumbnails)
-- -----------------------------------------------------------------------------

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    ('shop-assets', 'shop-assets', true, 10485760, ARRAY['image/jpeg', 'image/png', 'image/webp']),
    ('product-images', 'product-images', true, 10485760, ARRAY['image/jpeg', 'image/png', 'image/webp']),
    ('seller-videos', 'seller-videos', true, 104857600, ARRAY['video/mp4', 'video/quicktime', 'video/webm']),
    ('video-thumbnails', 'video-thumbnails', true, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp'])
ON CONFLICT (id) DO NOTHING;

DROP POLICY IF EXISTS storage_videos_public_read ON storage.objects;
CREATE POLICY storage_videos_public_read ON storage.objects
    FOR SELECT USING (bucket_id IN ('shop-assets', 'product-images', 'seller-videos', 'video-thumbnails'));

-- Extended shop profile & chat context columns (idempotent)
ALTER TABLE public.shops ADD COLUMN IF NOT EXISTS avatar_path text;
ALTER TABLE public.shops ADD COLUMN IF NOT EXISTS banner_path text;
ALTER TABLE public.shops ADD COLUMN IF NOT EXISTS base_shipping_idr bigint NOT NULL DEFAULT 8000;
ALTER TABLE public.shops ADD COLUMN IF NOT EXISTS free_shipping_min_idr bigint NOT NULL DEFAULT 100000;
ALTER TABLE public.shops ADD COLUMN IF NOT EXISTS allow_pickup boolean NOT NULL DEFAULT true;
ALTER TABLE public.shops ADD COLUMN IF NOT EXISTS allow_delivery boolean NOT NULL DEFAULT true;

ALTER TABLE public.shop_chats ADD COLUMN IF NOT EXISTS buyer_name text NOT NULL DEFAULT 'Pembeli WarungKa';
ALTER TABLE public.shop_chats ADD COLUMN IF NOT EXISTS last_sender_role text NOT NULL DEFAULT 'BUYER';
ALTER TABLE public.shop_chats ADD COLUMN IF NOT EXISTS context_type text;
ALTER TABLE public.shop_chats ADD COLUMN IF NOT EXISTS context_label text;
ALTER TABLE public.shop_chats ADD COLUMN IF NOT EXISTS context_thumbnail text;
