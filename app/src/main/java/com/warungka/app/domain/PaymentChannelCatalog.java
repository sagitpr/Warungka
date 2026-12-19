package com.warungka.app.domain;

import androidx.annotation.DrawableRes;

import com.warungka.app.R;

import java.util.Arrays;
import java.util.List;

/**
 * Shared catalog of all active payment channels for Profile PaymentMethodsActivity and CheckoutActivity.
 */
public final class PaymentChannelCatalog {

    public static final String GROUP_WALLET = "Dompet WarungKa";
    public static final String GROUP_QRIS = "QRIS";
    public static final String GROUP_EWALLET = "E-Wallet";
    public static final String GROUP_BANK_VA = "Transfer Bank / Virtual Account";

    public static class Channel {
        public final String code;
        public final String name;
        public final String description;
        public final String group;
        public final String providerKey;
        @DrawableRes
        public final int iconRes;

        public Channel(String code, String name, String description, String group, String providerKey, @DrawableRes int iconRes) {
            this.code = code;
            this.name = name;
            this.description = description;
            this.group = group;
            this.providerKey = providerKey;
            this.iconRes = iconRes;
        }
    }

    private PaymentChannelCatalog() {}

    public static List<Channel> getAllChannels(boolean includeWarungKaWallet) {
        if (includeWarungKaWallet) {
            return Arrays.asList(
                    new Channel("WALLET", "Saldo WarungKa", "Pembayaran instan langsung dari saldo", GROUP_WALLET, "wallet", R.drawable.ic_wallet),
                    new Channel("QRIS", "QRIS Instant", "Bebas biaya admin • Verifikasi otomatis", GROUP_QRIS, "qris_hmac", R.drawable.ic_pay_qris),
                    new Channel("GOPAY", "GoPay", "E-Wallet • Terhubung lewat verifikasi OTP", GROUP_EWALLET, "qris_hmac", R.drawable.ic_pay_gopay),
                    new Channel("OVO", "OVO", "E-Wallet • Pembayaran instan", GROUP_EWALLET, "qris_hmac", R.drawable.ic_pay_ovo),
                    new Channel("DANA", "DANA", "E-Wallet • Aman & cepat", GROUP_EWALLET, "qris_hmac", R.drawable.ic_pay_dana),
                    new Channel("SHOPEEPAY", "ShopeePay", "E-Wallet • Praktis untuk pesanan lokal", GROUP_EWALLET, "qris_hmac", R.drawable.ic_pay_shopeepay),
                    new Channel("BCA_VA", "BCA Virtual Account", "Transfer Bank • Virtual Account BCA", GROUP_BANK_VA, "qris_hmac", R.drawable.ic_pay_bank_bca),
                    new Channel("BRI_VA", "BRI Virtual Account", "Transfer Bank • Virtual Account BRI", GROUP_BANK_VA, "qris_hmac", R.drawable.ic_pay_bank_bri),
                    new Channel("MANDIRI_VA", "Mandiri Virtual Account", "Transfer Bank • Virtual Account Mandiri", GROUP_BANK_VA, "qris_hmac", R.drawable.ic_pay_bank_mandiri),
                    new Channel("BNI_VA", "BNI Virtual Account", "Transfer Bank • Virtual Account BNI", GROUP_BANK_VA, "qris_hmac", R.drawable.ic_pay_bank_bni)
            );
        }
        return Arrays.asList(
                new Channel("QRIS", "QRIS Instant", "Bebas biaya admin • Verifikasi otomatis", GROUP_QRIS, "qris_hmac", R.drawable.ic_pay_qris),
                new Channel("GOPAY", "GoPay", "E-Wallet • Terhubung lewat verifikasi OTP", GROUP_EWALLET, "qris_hmac", R.drawable.ic_pay_gopay),
                new Channel("OVO", "OVO", "E-Wallet • Pembayaran instan", GROUP_EWALLET, "qris_hmac", R.drawable.ic_pay_ovo),
                new Channel("DANA", "DANA", "E-Wallet • Aman & cepat", GROUP_EWALLET, "qris_hmac", R.drawable.ic_pay_dana),
                new Channel("SHOPEEPAY", "ShopeePay", "E-Wallet • Praktis untuk pesanan lokal", GROUP_EWALLET, "qris_hmac", R.drawable.ic_pay_shopeepay),
                new Channel("BCA_VA", "BCA Virtual Account", "Transfer Bank • Virtual Account BCA", GROUP_BANK_VA, "qris_hmac", R.drawable.ic_pay_bank_bca),
                new Channel("BRI_VA", "BRI Virtual Account", "Transfer Bank • Virtual Account BRI", GROUP_BANK_VA, "qris_hmac", R.drawable.ic_pay_bank_bri),
                new Channel("MANDIRI_VA", "Mandiri Virtual Account", "Transfer Bank • Virtual Account Mandiri", GROUP_BANK_VA, "qris_hmac", R.drawable.ic_pay_bank_mandiri),
                new Channel("BNI_VA", "BNI Virtual Account", "Transfer Bank • Virtual Account BNI", GROUP_BANK_VA, "qris_hmac", R.drawable.ic_pay_bank_bni)
        );
    }
}
