package com.warungka.app.repository;

import android.content.Context;

import com.warungka.app.model.MemberQrScan;
import com.warungka.app.model.Order;

import java.util.List;

/**
 * Domain repository for Seller Cashier Member QR Scans & atomic Koin/Pickup redemption.
 */
public class QrScanRepository {

    private final WarungKaRepository delegate;

    public QrScanRepository(Context context) {
        this.delegate = WarungKaRepository.getInstance(context);
    }

    public Order findActivePickupOrder(String shopId) {
        return delegate.findActivePickupOrderForShop(shopId);
    }

    public String redeemQrScan(String shopId, String memberCode, String memberName,
                               String actionType, String orderId, String orderRef,
                               int coinsAwarded, String idempotencyKey) {
        return delegate.recordMemberQrScan(shopId, memberCode, memberName, actionType,
                orderId, orderRef, coinsAwarded, idempotencyKey);
    }

    public List<MemberQrScan> getRecentScans(String shopId) {
        return delegate.getMemberQrScans(shopId);
    }
}
