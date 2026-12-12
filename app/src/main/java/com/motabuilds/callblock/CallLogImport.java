package com.motabuilds.callblock;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CallLog;

/**
 * Reads the last 30 days of incoming/missed/rejected calls from unknown numbers into CallBlock's
 * history, so repeat callers are suggested straight away. Only in the direct APK: the Play build
 * doesn't declare READ_CALL_LOG and learns from new calls instead.
 */
public final class CallLogImport {
    private CallLogImport() {}

    public static boolean available() {
        return BuildConfig.CALL_LOG_IMPORT;
    }

    public static boolean hasPermission(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED;
    }

    /** Returns how many calls were added. */
    public static int run(Context c) {
        if (!available() || !hasPermission(c)) return 0;
        long since = System.currentTimeMillis() - 30 * Store.DAY_MS;
        String[] cols = {CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.CACHED_NAME};
        String where = CallLog.Calls.DATE + ">? AND " + CallLog.Calls.TYPE + " IN (?,?,?,?)";
        String[] args = {String.valueOf(since),
                String.valueOf(CallLog.Calls.INCOMING_TYPE), String.valueOf(CallLog.Calls.MISSED_TYPE),
                String.valueOf(CallLog.Calls.REJECTED_TYPE), String.valueOf(CallLog.Calls.BLOCKED_TYPE)};
        int added = 0;
        try (Cursor cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, cols, where, args,
                CallLog.Calls.DATE + " DESC")) {
            if (cur == null) return 0;
            while (cur.moveToNext()) {
                String number = cur.getString(0);
                long date = cur.getLong(1);
                int type = cur.getInt(2);
                String name = cur.getString(3);
                if (name != null && !name.trim().isEmpty()) continue; // saved contact
                boolean blocked = type == CallLog.Calls.BLOCKED_TYPE || type == CallLog.Calls.REJECTED_TYPE;
                if (Store.recordCall(c, number, blocked, date)) added++;
            }
        } catch (Exception ignored) {
        }
        return added;
    }
}
