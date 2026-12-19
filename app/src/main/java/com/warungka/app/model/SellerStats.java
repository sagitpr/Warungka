package com.warungka.app.model;

/**
 * Aggregated real-time seller metrics computed from SQLite.
 */
public class SellerStats {
    public final int activeProducts;
    public final int archivedProducts;
    public final int lowStockProducts;
    public final int pendingOrders;
    public final int shippedOrders;
    public final int returnOrders;
    public final int completedOrders;
    public final double grossRevenue;
    public final int totalUnitsSold;
    public final int activeVouchers;

    public SellerStats(int activeProducts, int archivedProducts, int lowStockProducts,
                       int pendingOrders, int shippedOrders, int returnOrders,
                       int completedOrders, double grossRevenue, int totalUnitsSold,
                       int activeVouchers) {
        this.activeProducts = activeProducts;
        this.archivedProducts = archivedProducts;
        this.lowStockProducts = lowStockProducts;
        this.pendingOrders = pendingOrders;
        this.shippedOrders = shippedOrders;
        this.returnOrders = returnOrders;
        this.completedOrders = completedOrders;
        this.grossRevenue = grossRevenue;
        this.totalUnitsSold = totalUnitsSold;
        this.activeVouchers = activeVouchers;
    }
}
