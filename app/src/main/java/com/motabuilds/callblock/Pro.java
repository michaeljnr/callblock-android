package com.motabuilds.callblock;

import android.content.Context;

/** Whether Pro features are unlocked. The direct APK is always Pro; the Play build checks the subscription. */
public final class Pro {
    private Pro() {}

    public static boolean isPro(Context c) {
        return BuildConfig.ALL_PRO || Store.getFlag(c, Store.K_PRO_CACHE);
    }
}
