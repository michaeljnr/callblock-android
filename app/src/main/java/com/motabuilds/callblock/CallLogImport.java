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

    public static boolean canClean(Context c) {
        return available()
                && c.checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) == PackageManager.PERMISSION_GRANTED
                && hasPermission(c);
    }

    /**
     * Android (10+) always writes blocked calls into the phone's call log as "blocked", whatever the
     * blocking app asks. This removes those entries for numbers CallBlock blocked. Returns how many.
     */
    public static int cleanBlocked(Context c) {
        if (!canClean(c)) return 0;
        int removed = 0;
        String[] cols = {CallLog.Calls._ID, CallLog.Calls.NUMBER};
        // Every entry except calls you answered or made yourself: covers "blocked", "rejected",
        // "missed" and phone makers' own types (Samsung logs some blocked calls differently).
        String where = CallLog.Calls.TYPE + " NOT IN (?,?)";
        String[] args = {String.valueOf(CallLog.Calls.INCOMING_TYPE), String.valueOf(CallLog.Calls.OUTGOING_TYPE)};
        try (Cursor cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, cols, where, args, null)) {
            if (cur == null) return 0;
            while (cur.moveToNext()) {
                long id = cur.getLong(0);
                String number = cur.getString(1);
                if (!Store.wasBlockedByUs(c, number)) continue;
                removed += c.getContentResolver().delete(CallLog.Calls.CONTENT_URI,
                        CallLog.Calls._ID + "=?", new String[]{String.valueOf(id)});
            }
        } catch (Exception ignored) {
        }
        return removed;
    }

    /** Runs the cleanup a few times after a block, because Android writes the log entry a moment later. */
    public static void cleanSoon(Context c) {
        if (!canClean(c) || !Store.getFlag(c, Store.K_HIDE_FROM_LOG)) return;
        Context app = c.getApplicationContext();
        new Thread(() -> {
            long[] waits = {1500, 3000, 6000, 15000};
            for (long w : waits) {
                try {
                    Thread.sleep(w);
                } catch (InterruptedException e) {
                    return;
                }
                cleanBlocked(app);
            }
        }, "callblock-clean").start();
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
