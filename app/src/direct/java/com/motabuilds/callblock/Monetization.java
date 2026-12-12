package com.motabuilds.callblock;

import android.app.Activity;
import android.widget.LinearLayout;

/** Direct APK (your own install / sideload): everything unlocked, no ads, no payments. */
public final class Monetization {
    private Monetization() {}

    public static void init(Activity a, Runnable onProChanged) {}

    public static void addBanner(Activity a, LinearLayout container) {}

    public static boolean canBuy() {
        return false;
    }

    public static String priceLabel() {
        return "";
    }

    public static void buyPro(Activity a) {}

    public static void refresh(Activity a) {}

    public static void destroy() {}
}
