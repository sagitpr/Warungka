package com.warungka.app.repository;

import android.content.Context;

import com.warungka.app.model.WalletAccount;
import com.warungka.app.model.WalletTransaction;

import java.util.List;

/**
 * Domain repository for Seller Wallet (available_idr vs pending_idr escrow) & ledger history.
 */
public class WalletRepository {

    private final WarungKaRepository delegate;

    public WalletRepository(Context context) {
        this.delegate = WarungKaRepository.getInstance(context);
    }

    public WalletAccount getShopWallet(String shopId) {
        return delegate.getWalletAccount(shopId);
    }

    public List<WalletTransaction> getLedgerTransactions() {
        return delegate.getWalletTransactions();
    }

    public double getBuyerWalletBalance() {
        return delegate.getWalletBalance();
    }

    public int getKoinKriya() {
        return delegate.getKoinKriya();
    }
}
