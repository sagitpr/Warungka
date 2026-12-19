package com.warungka.app.utils;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.warungka.app.R;
import com.warungka.app.ui.main.OrderListActivity;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Layer 7 local notification helper with Android 8+ channels and Android 13+ permission checks.
 */
public final class NotificationHelper {

    public static final String CHANNEL_ORDERS = "warungka_orders";
    public static final String CHANNEL_CHAT = "warungka_chat";
    public static final String CHANNEL_PROMO = "warungka_promo";

    private static final AtomicInteger NOTIF_ID = new AtomicInteger(1000);

    private NotificationHelper() {
    }

    public static void createChannels(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;

        NotificationChannel orders = new NotificationChannel(
                CHANNEL_ORDERS, "Pesanan & Pengiriman", NotificationManager.IMPORTANCE_HIGH);
        orders.setDescription("Status pembayaran, pengemasan, pengiriman, dan pengembalian pesanan.");

        NotificationChannel chat = new NotificationChannel(
                CHANNEL_CHAT, "Pesan & Obrolan Toko", NotificationManager.IMPORTANCE_DEFAULT);
        chat.setDescription("Pesan baru dari galeri kriya dan pembeli.");

        NotificationChannel promo = new NotificationChannel(
                CHANNEL_PROMO, "Voucher & Promo", NotificationManager.IMPORTANCE_LOW);
        promo.setDescription("Informasi voucher dan promo galeri lokal.");

        manager.createNotificationChannel(orders);
        manager.createNotificationChannel(chat);
        manager.createNotificationChannel(promo);
    }

    public static void notifyOrderUpdate(Context context, String title, String message, int targetTabIndex) {
        SessionManager session = new SessionManager(context);
        if (!session.isNotifOrderEnabled()) return;
        Intent intent = new Intent(context, OrderListActivity.class);
        intent.putExtra(OrderListActivity.EXTRA_STATUS_INDEX, targetTabIndex);
        post(context, CHANNEL_ORDERS, title, message, intent);
    }

    public static void notifyPromo(Context context, String title, String message) {
        SessionManager session = new SessionManager(context);
        if (!session.isNotifPromoEnabled()) return;
        post(context, CHANNEL_PROMO, title, message, null);
    }

    public static void notifyLocalDemoOtp(Context context, String otpCode, int validSeconds) {
        if (!com.warungka.app.BuildConfig.DEBUG) return;
        createChannels(context);
        post(
                context,
                CHANNEL_ORDERS,
                "[Demo Lokal] Kode OTP WarungKa",
                "Kode OTP Anda: " + otpCode + " (berlaku " + validSeconds + " detik). Jangan bagikan ke siapa pun.",
                null
        );
    }

    private static void post(Context context, String channelId, String title, String message, Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_logo_warungka)
                    .setColor(ContextCompat.getColor(context, R.color.emerald_primary))
                    .setColorized(false)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                    .setAutoCancel(true)
                    .setPriority(CHANNEL_ORDERS.equals(channelId)
                            ? NotificationCompat.PRIORITY_HIGH : NotificationCompat.PRIORITY_DEFAULT);

            if (intent != null) {
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
                PendingIntent pi = PendingIntent.getActivity(context, NOTIF_ID.get(), intent, flags);
                builder.setContentIntent(pi);
            }

            NotificationManagerCompat.from(context).notify(NOTIF_ID.incrementAndGet(), builder.build());
        } catch (RuntimeException e) {
            AppLogger.w("NotificationHelper", "Skipping notification: " + e.getMessage());
        }
    }
}
