# CallBlock: Play Store, Ads & Payments Setup

Everything Google needs from you, in order. Files referenced here are in this `docs` folder
and in the GitHub release (`CallBlock-PlayStore.aab`).

---

## Two versions of the app

| | **CallBlock.apk** (direct) | **CallBlock-PlayStore.aab** (Play Store) |
|---|---|---|
| Who it's for | You, and people you send the APK to | The public, via Google Play |
| Ads | None | One banner at the bottom (free users) |
| Pro features | Always unlocked | Unlocked by monthly subscription |
| Scan call log | Yes | No (Google restricts the permission; the app learns from new calls instead) |

---

## Step 1: Google Play developer account (one-time US$25)

1. Go to **play.google.com/console/signup** and sign in with the Google account you want to own the app.
2. Choose **Yourself** (personal), or **Organization** if MOTA BUILDS is registered with CAC. An organization account needs a D-U-N-S number but skips the testing rule in step 3.
3. Pay the $25 fee and complete identity verification (ID plus phone number).

## Step 2: Create the app

1. Play Console › **Create app**
   - App name: `CallBlock – Spam Call Blocker`
   - Default language: English (United Kingdom) or English (United States)
   - App or game: **App** · Free or paid: **Free** (Pro is an in-app subscription)
2. **Setup › App signing**: keep the default **Play App Signing**. The `.aab` is already signed with your upload key (`app/release.jks` in the repo, password `motabuilds`). Keep that file safe because every future update must be signed with it.

## Step 3: Testing (personal accounts)

New personal accounts usually have to run a **closed test with at least 12 testers for 14 days** before they can publish to everyone.
1. **Testing › Closed testing › Create track** › upload `CallBlock-PlayStore.aab`.
2. Add testers' Gmail addresses (friends, students, family). Share the opt-in link with them.
3. They install CallBlock from the link and keep it installed for 14 days.
4. Then go to **Dashboard › Apply for production**.

## Step 4: Store listing (Grow › Store presence › Main store listing)

- Short description, full description: copy from `store-listing.md`
- App icon: `play-icon-512.png`
- Feature graphic: `feature-graphic-1024x500.png`
- Phone screenshots (2–8): take them on your phone from the app. Best screens: the main screen with "Protection is ON", the Suggested blocks list, Your block rules, and the Blocked calls list.
- Category: **Communication** · Tags: Call blocker, Caller ID
- Contact email: your support email

## Step 5: App content (Policy › App content)

| Section | Answer |
|---|---|
| Privacy policy | Upload `privacy-policy.html` to your website (e.g. motabuilds.com/callblock/privacy) and paste the link |
| Ads | **Yes, my app contains ads** |
| App access | All functionality is available without special access |
| Content rating | Fill in the questionnaire: Utility/Communication, no violence etc. You'll get **Everyone / 3+** |
| Target audience | **18 and over** (keeps you out of the children's-apps rules) |
| News app | No |
| Government app | No |
| Financial features | None |
| Health | None |
| Data safety | See the table below |
| Permissions declaration: Contacts | **Core functionality: Spam or call blocking.** Explain: *"CallBlock checks whether an incoming caller is in the user's contacts so that saved contacts are never blocked. Contacts are read on the device only and never uploaded."* |

### Data safety answers (Play Store version)

- **Does your app collect or share user data?** Yes, through the AdMob ads SDK only.
- **Is all user data encrypted in transit?** Yes
- **Can users request deletion?** Yes, by uninstalling. All CallBlock data lives only on the phone.

| Data type | Collected | Shared | Why | Optional? |
|---|---|---|---|---|
| Device or other IDs (advertising ID) | Yes | Yes (Google AdMob) | Advertising, Analytics, Fraud prevention | Required for free users |
| Approximate location (from IP, by AdMob) | Yes | Yes | Advertising | Required for free users |
| App interactions (ad clicks/views) | Yes | Yes | Advertising, Analytics | Required for free users |
| Crash logs / diagnostics (AdMob) | Yes | Yes | Analytics | Required for free users |
| Phone numbers, call history, contacts | **No.** Processed on the device only, never sent anywhere | No | — | — |
| Purchase history | Handled by Google Play Billing, not by CallBlock | — | — | — |

---

## Step 6: Payments: the Pro subscription

1. Play Console › **Setup › Payments profile**: create a merchant/payments profile and add your bank account. Check that Nigeria is listed as a supported merchant country when you do this. If it isn't, Google won't let you sell subscriptions, and the app can still earn from ads.
2. **Monetize › Products › Subscriptions › Create subscription**
   - Product ID: **`callblock_pro_monthly`** (must match exactly, it's in the code)
   - Name: CallBlock Pro
   - Add a **base plan**: Auto-renewing, Billing period **Monthly**, ID `monthly`
   - Price: suggested **₦500/month** (Play sets other countries automatically; you can edit them)
   - Optional offer: **7-day free trial** for new subscribers. It increases sign-ups a lot.
   - **Activate** the base plan.
3. The Go Pro button works once the app is installed **from the Play Store** (testing track is fine). Add your own Gmail as a **License tester** (Setup › License testing) to buy without being charged.

Google's fee on subscriptions is 10–15%; you get the rest monthly to your bank.

---

## Step 7: Ads: AdMob (not AdSense)

**AdSense is for websites. Ads inside Android apps use AdMob**, Google's app version of AdSense. Your earnings and payments work the same way, and if you already have AdSense, AdMob can link to that payment account.

1. Go to **admob.google.com** and sign in with the same Google account.
2. **Apps › Add app** › Android › "Is the app listed on a supported app store?" Choose **No** for now (you can link it after it goes live).
3. Note the **App ID**: looks like `ca-app-pub-1234567890123456~1234567890`
4. **Ad units › Add ad unit › Banner** › name it "Main banner" › note the **Ad unit ID**: looks like `ca-app-pub-1234567890123456/1234567890`
5. Open `app/build.gradle` in the GitHub repo and replace the top three lines:
   ```
   def ADMOB_APP_ID    = 'ca-app-pub-YOUR-APP-ID'
   def ADMOB_BANNER_ID = 'ca-app-pub-YOUR-BANNER-ID'
   def PRO_PRODUCT_ID  = 'callblock_pro_monthly'
   ```
   Also raise `versionCode` by 1 (e.g. 2 → 3) whenever you upload a new build.
   GitHub then builds a new `.aab` automatically. Upload that one to Play.
6. Until you do this the app shows Google's **"Test Ad"** banners. That's normal and safe.
7. **Never tap your own real ads**, because AdMob bans accounts for that.

---

## Step 8: Updates

Change code › push to GitHub › a new release appears with a fresh `CallBlock.apk` and `CallBlock-PlayStore.aab`. Upload the `.aab` in Play Console › Production › Create new release. Remember to raise `versionCode` each time.

---

## Later: features that need a server

These Truecaller-style features need an online backend (a small server or Firebase) and Google sign-in. They're the next phase once you have users:

- **Community spam list**: numbers blocked by many users get blocked for everyone automatically. This is the biggest selling point.
- **Caller name lookup** for unknown numbers
- **Cloud backup** of rules tied to the Google account
- **Spam reports and a "spam score"** shown on incoming calls
