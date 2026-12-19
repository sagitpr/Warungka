package com.warungka.app.ui.main;

/**
 * Dedicated SELLER dashboard entrypoint (strictly separated from buyer storefront actions).
 * Exposes inventory CRUD, consignment tags, fulfillment filters, video uploader, escrow wallet,
 * and seller chat context only.
 */
public class ShopSellerDashboardActivity extends SellerModeActivity {
    public static final String EXTRA_EDIT_PRODUCT_ID = "extra_edit_product_id";
}
