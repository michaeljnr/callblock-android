package com.motabuilds.callblock;

import android.Manifest;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.telecom.Call;
import android.telecom.CallScreeningService;

/** Android calls this for every incoming call once CallBlock is the "Caller ID & spam" app. */
public class BlockerService extends CallScreeningService {

    @Override
    public void onScreenCall(Call.Details details) {
        String reason = null;
        String number = null;
        try {
            Store.seedIfNeeded(this);
            if (details.getCallDirection() == Call.Details.DIRECTION_INCOMING
                    && Store.getFlag(this, Store.K_ENABLED)) {
                Uri handle = details.getHandle();
                number = handle == null ? null : handle.getSchemeSpecificPart();
                reason = decide(number);
            }
        } catch (Exception e) {
            reason = null; // never block by accident
        }

        CallResponse.Builder r = new CallResponse.Builder();
        if (reason != null) {
            boolean hideFromLog = Store.getFlag(this, Store.K_HIDE_FROM_LOG);
            r.setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipCallLog(hideFromLog)
                    .setSkipNotification(true);
            Store.log(this, number, reason);
        }
        respondToCall(details, r.build());
    }

    private String decide(String number) {
        boolean hidden = number == null || Store.normalize(number).isEmpty();
        if (hidden) {
            return Store.getFlag(this, Store.K_BLOCK_HIDDEN) ? "hidden number" : null;
        }

        boolean inContacts = isContact(number);
        if (inContacts && Store.getFlag(this, Store.K_ALLOW_CONTACTS)) return null;

        String rule = Store.matchingRule(this, number);
        if (rule != null) return "rule " + rule;

        if (Store.getFlag(this, Store.K_BLOCK_UNKNOWN) && !inContacts
                && checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            return "not in contacts";
        }
        return null;
    }

    private boolean isContact(String number) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor c = getContentResolver().query(uri,
                new String[]{ContactsContract.PhoneLookup._ID}, null, null, null)) {
            return c != null && c.moveToFirst();
        } catch (Exception e) {
            return false;
        }
    }
}
