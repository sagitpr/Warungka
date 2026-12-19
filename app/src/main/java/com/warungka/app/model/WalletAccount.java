package com.warungka.app.model;

public class WalletAccount {
    public final String shopId;
    public final double availableIdr;
    public final double pendingIdr;

    public WalletAccount(String shopId, double availableIdr, double pendingIdr) {
        this.shopId = shopId;
        this.availableIdr = Math.max(0.0, availableIdr);
        this.pendingIdr = Math.max(0.0, pendingIdr);
    }
}
