package com.warungka.app.utils;

import java.text.NumberFormat;
import java.util.Locale;

public class CurrencyFormatter {

    private static final Locale LOCALE_ID = new Locale("in", "ID");

    public static String formatRupiah(double amount) {
        NumberFormat formatter = NumberFormat.getCurrencyInstance(LOCALE_ID);
        formatter.setMaximumFractionDigits(0);
        return formatter.format(amount).replace("Rp", "Rp ");
    }

    public static String formatRupiah(long amount) {
        return formatRupiah((double) amount);
    }
}
