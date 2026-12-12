package com.motabuilds.callblock;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Rules, settings, call history and blocked-call log, kept in SharedPreferences. */
public final class Store {
    private static final String PREFS = "callblock";
    private static final String K_RULES = "rules";
    private static final String K_LOG = "log";
    private static final String K_HISTORY = "history";
    private static final String K_DISMISSED = "dismissed";
    private static final String K_SEEDED = "seeded";
    private static final String K_V2 = "seeded_v2";
    private static final String K_TOTAL = "total_blocked";
    public static final String K_PRO_CACHE = "pro_cache";

    public static final String K_ENABLED = "enabled";
    public static final String K_ALLOW_CONTACTS = "allow_contacts";
    public static final String K_BLOCK_HIDDEN = "block_hidden";
    public static final String K_BLOCK_UNKNOWN = "block_unknown";
    public static final String K_HIDE_FROM_LOG = "hide_from_log";
    public static final String K_AUTO_REPEAT = "auto_repeat";
    public static final String K_NIGHT = "night_mode";

    public static final int FREE_RULE_LIMIT = 5;
    private static final int MAX_LOG = 300;
    private static final int MAX_HISTORY = 1500;
    public static final long DAY_MS = 24L * 60 * 60 * 1000;

    /** Auto-block: same unknown number this many times within 24 hours (this call included). */
    public static final int REPEAT_CALLS = 3;
    /** Auto-block / suggest: this many different unknown numbers sharing the first 7 digits. */
    public static final int SERIES_NUMBERS = 3;
    public static final int SERIES_PREFIX_LEN = 7;

    /** Starting rules taken from the spam calls in the original screenshot. */
    private static final String[] DEFAULT_RULES = {"0201414", "020859", "0201527", "0708064"};

    private Store() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void seedIfNeeded(Context c) {
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit();
        if (!p.getBoolean(K_SEEDED, false)) {
            e.putString(K_RULES, String.join("\n", DEFAULT_RULES))
                    .putBoolean(K_ENABLED, true)
                    .putBoolean(K_ALLOW_CONTACTS, true)
                    .putBoolean(K_BLOCK_HIDDEN, false)
                    .putBoolean(K_BLOCK_UNKNOWN, false)
                    .putBoolean(K_HIDE_FROM_LOG, true)
                    .putBoolean(K_SEEDED, true);
        }
        if (!p.getBoolean(K_V2, false)) { // new v2 settings, also for people updating from v1
            e.putBoolean(K_AUTO_REPEAT, true)
                    .putBoolean(K_NIGHT, false)
                    .putBoolean(K_V2, true);
        }
        e.apply();
    }

    public static boolean getFlag(Context c, String key) {
        return prefs(c).getBoolean(key, false);
    }

    public static void setFlag(Context c, String key, boolean v) {
        prefs(c).edit().putBoolean(key, v).apply();
    }

    // ================= rules =================

    public static List<String> rules(Context c) {
        return lines(prefs(c).getString(K_RULES, ""));
    }

    private static void saveRules(Context c, List<String> rules) {
        prefs(c).edit().putString(K_RULES, String.join("\n", rules)).apply();
    }

    /** Cleans what the user typed into a rule. Returns null if it is not usable. */
    public static String cleanRule(String input) {
        if (input == null) return null;
        StringBuilder b = new StringBuilder();
        for (char ch : input.trim().toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isDigit(ch) || ch == '*' || ch == '?' || ch == 'x') b.append(ch);
        }
        String s = b.toString();
        if (s.startsWith("00234")) s = s.substring(2);
        if (s.startsWith("234") && s.length() > 4) s = "0" + s.substring(3);
        int digits = 0;
        for (char ch : s.toCharArray()) if (Character.isDigit(ch)) digits++;
        return digits >= 3 ? s : null; // 3+ real digits so a typo can't block everyone
    }

    public static boolean addRule(Context c, String rule) {
        List<String> r = rules(c);
        if (r.contains(rule)) return false;
        r.add(0, rule);
        saveRules(c, r);
        return true;
    }

    public static void removeRule(Context c, String rule) {
        List<String> r = rules(c);
        r.remove(rule);
        saveRules(c, r);
    }

    /** Adds rules from a backup text. Returns how many were new. */
    public static int importRules(Context c, String text) {
        int n = 0;
        for (String line : text.split("[\\n,;]")) {
            String r = cleanRule(line);
            if (r != null && addRule(c, r)) n++;
        }
        return n;
    }

    // ================= matching =================

    /** Any incoming number → local Nigerian form: digits only, 234... → 0... */
    public static String normalize(String number) {
        if (number == null) return "";
        StringBuilder b = new StringBuilder();
        for (char ch : number.toCharArray()) if (Character.isDigit(ch)) b.append(ch);
        String s = b.toString();
        if (s.startsWith("00234")) s = s.substring(2);
        if (s.startsWith("234") && s.length() >= 12) s = "0" + s.substring(3);
        return s;
    }

    /** A rule matches numbers that START WITH it. '?'/'x' = any one digit, '*' = any digits. */
    public static boolean ruleMatches(String rule, String normalizedNumber) {
        StringBuilder rx = new StringBuilder("^");
        for (char ch : rule.toCharArray()) {
            if (ch == '*') rx.append("\\d*");
            else if (ch == '?' || ch == 'x') rx.append("\\d");
            else if (Character.isDigit(ch)) rx.append(ch);
        }
        rx.append(".*");
        return Pattern.matches(rx.toString(), normalizedNumber);
    }

    public static String matchingRule(Context c, String rawNumber) {
        String n = normalize(rawNumber);
        if (n.isEmpty()) return null;
        for (String rule : rules(c)) if (ruleMatches(rule, n)) return rule;
        return null;
    }

    /** True if CallBlock blocked this number (a rule matches it, or history shows it blocked). */
    public static boolean wasBlockedByUs(Context c, String rawNumber) {
        String n = normalize(rawNumber);
        if (n.isEmpty()) return false;
        if (matchingRule(c, n) != null) return true;
        for (String rec : lines(prefs(c).getString(K_HISTORY, ""))) {
            String[] p = rec.split("\\|");
            if (p.length >= 3 && p[1].equals(n) && "B".equals(p[2])) return true;
        }
        return false;
    }

    // ================= call history (unknown callers only) =================

    /** One record per incoming call from a number not in contacts: time|number|B or A. */
    public static synchronized boolean recordCall(Context c, String number, boolean blocked, long when) {
        String n = normalize(number);
        if (n.isEmpty()) return false;
        List<String> h = lines(prefs(c).getString(K_HISTORY, ""));
        // the same call (number within 60 s) is only stored once, e.g. when importing the call log
        for (String rec : h) {
            String[] p = rec.split("\\|");
            if (p.length >= 3 && p[1].equals(n) && Math.abs(parseLong(p[0]) - when) < 60_000) return false;
        }
        h.add(0, when + "|" + n + "|" + (blocked ? "B" : "A"));
        h.sort((a, b) -> Long.compare(parseLong(b.split("\\|")[0]), parseLong(a.split("\\|")[0])));
        while (h.size() > MAX_HISTORY) h.remove(h.size() - 1);
        prefs(c).edit().putString(K_HISTORY, String.join("\n", h)).apply();
        return true;
    }

    /** Calls from this number (normalized) since a time. */
    public static int callsSince(Context c, String normalized, long since) {
        int count = 0;
        for (String rec : lines(prefs(c).getString(K_HISTORY, ""))) {
            String[] p = rec.split("\\|");
            if (p.length >= 3 && p[1].equals(normalized) && parseLong(p[0]) >= since) count++;
        }
        return count;
    }

    /** Different numbers sharing this prefix since a time. */
    public static Set<String> numbersWithPrefixSince(Context c, String prefix, long since) {
        Set<String> out = new HashSet<>();
        for (String rec : lines(prefs(c).getString(K_HISTORY, ""))) {
            String[] p = rec.split("\\|");
            if (p.length >= 3 && p[1].startsWith(prefix) && parseLong(p[0]) >= since) out.add(p[1]);
        }
        return out;
    }

    /** A suggestion the user can block with one tap. */
    public static final class Suggestion {
        public final String rule;      // number or prefix to block
        public final String title;
        public final String detail;

        Suggestion(String rule, String title, String detail) {
            this.rule = rule;
            this.title = title;
            this.detail = detail;
        }
    }

    /** Repeat callers and number series from the last 30 days that no rule blocks yet. */
    public static List<Suggestion> suggestions(Context c) {
        long since = System.currentTimeMillis() - 30 * DAY_MS;
        Set<String> dismissed = new HashSet<>(lines(prefs(c).getString(K_DISMISSED, "")));
        List<String> rules = rules(c);

        Map<String, Integer> perNumber = new LinkedHashMap<>();
        Map<String, Long> lastCall = new HashMap<>();
        for (String rec : lines(prefs(c).getString(K_HISTORY, ""))) {
            String[] p = rec.split("\\|");
            if (p.length < 3) continue;
            long t = parseLong(p[0]);
            if (t < since) continue;
            String n = p[1];
            boolean covered = false;
            for (String r : rules) if (ruleMatches(r, n)) { covered = true; break; }
            if (covered) continue;
            perNumber.put(n, perNumber.getOrDefault(n, 0) + 1);
            if (!lastCall.containsKey(n) || lastCall.get(n) < t) lastCall.put(n, t);
        }

        // Number series: several different numbers with the same first 7 digits
        Map<String, Set<String>> series = new LinkedHashMap<>();
        for (String n : perNumber.keySet()) {
            if (n.length() < SERIES_PREFIX_LEN + 2) continue;
            series.computeIfAbsent(n.substring(0, SERIES_PREFIX_LEN), k -> new HashSet<>()).add(n);
        }

        List<Suggestion> out = new ArrayList<>();
        Set<String> inSeries = new HashSet<>();
        for (Map.Entry<String, Set<String>> e : series.entrySet()) {
            if (e.getValue().size() < SERIES_NUMBERS || dismissed.contains(e.getKey())) continue;
            int calls = 0;
            for (String n : e.getValue()) calls += perNumber.get(n);
            inSeries.addAll(e.getValue());
            out.add(new Suggestion(e.getKey(),
                    e.getValue().size() + " numbers starting with " + e.getKey() + "…",
                    calls + " calls in 30 days. Looks like an automated series."));
        }
        for (Map.Entry<String, Integer> e : perNumber.entrySet()) {
            if (e.getValue() < 2 || inSeries.contains(e.getKey()) || dismissed.contains(e.getKey())) continue;
            out.add(new Suggestion(e.getKey(), e.getKey(),
                    "Called " + e.getValue() + " times • last " + when(lastCall.get(e.getKey()))));
        }
        return out;
    }

    public static void dismiss(Context c, String rule) {
        List<String> d = lines(prefs(c).getString(K_DISMISSED, ""));
        if (!d.contains(rule)) d.add(rule);
        prefs(c).edit().putString(K_DISMISSED, String.join("\n", d)).apply();
    }

    // ================= night mode =================

    /** True between 10pm and 7am. */
    public static boolean isNight() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h >= 22 || h < 7;
    }

    // ================= blocked log & stats =================

    public static synchronized void log(Context c, String number, String reason) {
        String entry = when(System.currentTimeMillis()) + "  •  "
                + (number == null || number.isEmpty() ? "Hidden number" : number) + "  •  " + reason;
        List<String> l = logEntries(c);
        l.add(0, entry.replace("\n", " "));
        while (l.size() > MAX_LOG) l.remove(l.size() - 1);
        SharedPreferences p = prefs(c);
        p.edit().putString(K_LOG, String.join("\n", l))
                .putLong(K_TOTAL, p.getLong(K_TOTAL, 0) + 1).apply();
    }

    public static List<String> logEntries(Context c) {
        return lines(prefs(c).getString(K_LOG, ""));
    }

    public static void clearLog(Context c) {
        prefs(c).edit().remove(K_LOG).apply();
    }

    public static long totalBlocked(Context c) {
        return prefs(c).getLong(K_TOTAL, 0);
    }

    /** Blocked calls since a time, counted from history. */
    public static int blockedSince(Context c, long since) {
        int n = 0;
        for (String rec : lines(prefs(c).getString(K_HISTORY, ""))) {
            String[] p = rec.split("\\|");
            if (p.length >= 3 && "B".equals(p[2]) && parseLong(p[0]) >= since) n++;
        }
        return n;
    }

    public static long startOfToday() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    // ================= helpers =================

    static String when(long t) {
        return new SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(new Date(t));
    }

    private static List<String> lines(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String s : raw.split("\n")) {
            s = s.trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (Exception e) {
            return 0;
        }
    }
}
