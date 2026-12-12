package com.motabuilds.callblock;

import android.Manifest;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.telecom.Call;
import android.telecom.CallScreeningService;

import java.util.Set;

/**
 * Android asks this service about every incoming call BEFORE the phone rings, once CallBlock is
 * the "Caller ID & spam" app. Blocked calls are rejected silently: no ring, no vibration.
 */
public class BlockerService extends CallScreeningService {

    @Override
    public void onScreenCall(Call.Details details) {
        String reason = null;
        String number = null;
        boolean unknown = false;
        try {
            Store.seedIfNeeded(this);
            if (details.getCallDirection() == Call.Details.DIRECTION_INCOMING
                    && Store.getFlag(this, Store.K_ENABLED)) {
                Uri handle = details.getHandle();
                number = handle == null ? null : handle.getSchemeSpecificPart();
                boolean hidden = Store.normalize(number).isEmpty();
                boolean inContacts = !hidden && isContact(number);
                unknown = !hidden && !inContacts;
                reason = decide(number, hidden, inContacts);
            }
        } catch (Exception e) {
            reason = null; // never block by accident
        }

        CallResponse.Builder r = new CallResponse.Builder();
        if (reason != null) {
            r.setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipCallLog(Store.getFlag(this, Store.K_HIDE_FROM_LOG))
                    .setSkipNotification(true);
        }
        respondToCall(details, r.build());

        try {
            if (unknown) Store.recordCall(this, number, reason != null, System.currentTimeMillis());
            if (reason != null) {
                Store.log(this, number, reason);
                CallLogImport.cleanSoon(this);
            }
        } catch (Exception ignored) {
        }
    }

    private String decide(String number, boolean hidden, boolean inContacts) {
        if (hidden) {
            return Store.getFlag(this, Store.K_BLOCK_HIDDEN) ? "hidden number" : null;
        }
        if (inContacts && Store.getFlag(this, Store.K_ALLOW_CONTACTS)) return null;

        String rule = Store.matchingRule(this, number);
        if (rule != null) return "rule " + rule;
        if (inContacts) return null;

        boolean pro = Pro.isPro(this);
        String n = Store.normalize(number);
        long now = System.currentTimeMillis();

        if (pro && Store.getFlag(this, Store.K_AUTO_REPEAT)) {
            // Same number calling again and again
            int calls = Store.callsSince(this, n, now - Store.DAY_MS) + 1;
            if (calls >= Store.REPEAT_CALLS) {
                Store.addRule(this, n);
                return "auto: called " + calls + "× in 24h";
            }
            // Many different numbers from the same series (robocaller rotating numbers)
            if (n.length() >= Store.SERIES_PREFIX_LEN + 2) {
                String prefix = n.substring(0, Store.SERIES_PREFIX_LEN);
                Set<String> seen = Store.numbersWithPrefixSince(this, prefix, now - 7 * Store.DAY_MS);
                seen.add(n);
                if (seen.size() >= Store.SERIES_NUMBERS) {
                    Store.addRule(this, prefix);
                    return "auto: series " + prefix + "…";
                }
            }
        }
        if (pro && Store.getFlag(this, Store.K_NIGHT) && Store.isNight()) {
            return "night mode";
        }
        if (pro && Store.getFlag(this, Store.K_BLOCK_UNKNOWN) && hasContactsPermission()) {
            return "not in contacts";
        }
        return null;
    }

    private boolean hasContactsPermission() {
        return checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isContact(String number) {
        if (!hasContactsPermission()) return false;
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor c = getContentResolver().query(uri,
                new String[]{ContactsContract.PhoneLookup._ID}, null, null, null)) {
            return c != null && c.moveToFirst();
        } catch (Exception e) {
            return false;
        }
    }
}
