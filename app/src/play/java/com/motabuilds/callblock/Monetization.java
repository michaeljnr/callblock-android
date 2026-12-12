package com.motabuilds.callblock;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.MobileAds;

import java.util.Collections;
import java.util.List;

/**
 * Play Store build: free users see one banner ad; "CallBlock Pro" is a monthly subscription
 * sold through Google Play Billing. Put your real IDs in app/build.gradle (see docs/PLAY_STORE_SETUP.md).
 */
public final class Monetization {
    private Monetization() {}

    private static BillingClient billing;
    private static ProductDetails proDetails;
    private static Runnable listener;
    private static AdView adView;
    private static final Handler main = new Handler(Looper.getMainLooper());

    public static void init(Activity a, Runnable onProChanged) {
        listener = onProChanged;
        if (!Pro.isPro(a)) {
            try {
                MobileAds.initialize(a, status -> {});
            } catch (Throwable ignored) {
            }
        }
        if (billing != null) {
            refresh(a);
            return;
        }
        billing = BillingClient.newBuilder(a.getApplicationContext())
                .setListener((result, purchases) -> {
                    if (result.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
                        handle(a, purchases);
                    }
                })
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .build();
        billing.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult r) {
                if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) return;
                loadProduct();
                refresh(a);
            }

            @Override
            public void onBillingServiceDisconnected() {
                billing = null;
            }
        });
    }

    private static void loadProduct() {
        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
                .setProductList(Collections.singletonList(QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(BuildConfig.PRO_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()))
                .build();
        billing.queryProductDetailsAsync(params, (r, result) -> {
            List<ProductDetails> list = result == null ? null : result.getProductDetailsList();
            if (list != null && !list.isEmpty()) {
                proDetails = list.get(0);
                notifyChanged();
            }
        });
    }

    /** Re-checks the subscription (also catches cancellations/expiry). */
    public static void refresh(Activity a) {
        if (billing == null || !billing.isReady()) return;
        billing.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
                        .setProductType(BillingClient.ProductType.SUBS).build(),
                (r, purchases) -> {
                    if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) return;
                    handle(a, purchases);
                });
    }

    private static void handle(Activity a, List<Purchase> purchases) {
        boolean pro = false;
        for (Purchase p : purchases) {
            if (!p.getProducts().contains(BuildConfig.PRO_PRODUCT_ID)) continue;
            if (p.getPurchaseState() != Purchase.PurchaseState.PURCHASED) continue;
            pro = true;
            if (!p.isAcknowledged()) {
                billing.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(p.getPurchaseToken()).build(), r -> {});
            }
        }
        boolean was = Store.getFlag(a, Store.K_PRO_CACHE);
        Store.setFlag(a, Store.K_PRO_CACHE, pro);
        if (pro != was) {
            main.post(() -> {
                if (pro) Toast.makeText(a, "CallBlock Pro is active. Thank you!", Toast.LENGTH_LONG).show();
            });
        }
        notifyChanged();
    }

    private static void notifyChanged() {
        if (listener != null) main.post(listener);
    }

    public static void addBanner(Activity a, LinearLayout container) {
        container.removeAllViews();
        if (adView != null) {
            adView.destroy();
            adView = null;
        }
        if (Pro.isPro(a)) return;
        try {
            adView = new AdView(a);
            adView.setAdSize(AdSize.BANNER);
            adView.setAdUnitId(BuildConfig.ADMOB_BANNER_ID);
            container.addView(adView);
            adView.loadAd(new AdRequest.Builder().build());
        } catch (Throwable ignored) {
        }
    }

    public static boolean canBuy() {
        return true;
    }

    public static String priceLabel() {
        try {
            if (proDetails != null && proDetails.getSubscriptionOfferDetails() != null) {
                List<ProductDetails.PricingPhase> phases = proDetails.getSubscriptionOfferDetails().get(0)
                        .getPricingPhases().getPricingPhaseList();
                return phases.get(phases.size() - 1).getFormattedPrice() + " / month";
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    public static void buyPro(Activity a) {
        if (billing == null || !billing.isReady() || proDetails == null
                || proDetails.getSubscriptionOfferDetails() == null) {
            Toast.makeText(a, "Pro isn't available yet. Install CallBlock from the Play Store and try again.",
                    Toast.LENGTH_LONG).show();
            if (billing == null) init(a, listener);
            return;
        }
        String offer = proDetails.getSubscriptionOfferDetails().get(0).getOfferToken();
        BillingFlowParams params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(Collections.singletonList(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                                .setProductDetails(proDetails)
                                .setOfferToken(offer)
                                .build()))
                .build();
        billing.launchBillingFlow(a, params);
    }

    public static void destroy() {
        if (adView != null) {
            adView.destroy();
            adView = null;
        }
    }
}
