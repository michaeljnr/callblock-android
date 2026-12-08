package com.motabuilds.callblock;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Rules, settings and blocked-call log, kept in SharedPreferences. */
public final class Store {
    private static final String PREFS = "callblock";
    private static final String K_RULES = "rules";
    private static final String K_LOG = "log";
    private static final String K_SEEDED = "seeded";
    public static final String K_ENABLED = "enabled";
    public static final String K_ALLOW_CONTACTS = "allow_contacts";
    public static final String K_BLOCK_HIDDEN = "block_hidden";
    public static final String K_BLOCK_UNKNOWN = "block_unknown";
    public static final String K_HIDE_FROM_LOG = "hide_from_log";
    private static final int MAX_LOG = 300;

    /** Starting rules taken from the spam calls in the screenshot. */
    private static final String[] DEFAULT_RULES = {"0201414", "020859", "0201527", "0708064"};

    private Store() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void seedIfNeeded(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getBoolean(K_SEEDED, false)) return;
        p.edit()
                .putString(K_RULES, String.join("\n", DEFAULT_RULES))
                .putBoolean(K_ENABLED, true)
                .putBoolean(K_ALLOW_CONTACTS, true)
                .putBoolean(K_BLOCK_HIDDEN, false)
                .putBoolean(K_BLOCK_UNKNOWN, false)
                .putBoolean(K_HIDE_FROM_LOG, false)
                .putBoolean(K_SEEDED, true)
                .apply();
    }

    public static boolean getFlag(Context c, String key) {
        return prefs(c).getBoolean(key, false);
    }

    public static void setFlag(Context c, String key, boolean v) {
        prefs(c).edit().putBoolean(key, v).apply();
    }

    // ---------- rules ----------

    public static List<String> rules(Context c) {
        List<String> out = new ArrayList<>();
        String raw = prefs(c).getString(K_RULES, "");
        for (String s : raw.split("\n")) {
            s = s.trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static void saveRules(Context c, List<String> rules) {
        prefs(c).edit().putString(K_RULES, String.join("\n", rules)).apply();
    }

    /** Cleans what the user typed into a rule. Returns null if it is not usable. */
    public static String cleanRule(String input) {
        if (input == null) return null;
        StringBuilder b = new StringBuilder();
        for (char ch : input.trim().toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isDigit(ch) || ch == '*' || ch == '?' || ch == 'x' || ch == '+') b.append(ch);
        }
        String s = b.toString();
        if (s.startsWith("+")) s = s.substring(1);
        s = s.replace("+", "");
        // +234 / 234 form -> local 0 form
        if (s.startsWith("234") && s.length() > 4) s = "0" + s.substring(3);
        // Must contain at least 3 real digits so one typo can't block everything
        int digits = 0;
        for (char ch : s.toCharArray()) if (Character.isDigit(ch)) digits++;
        return digits >= 3 ? s : null;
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

    // ---------- matching ----------

    /** Turns any incoming number into local Nigerian form: digits only, 234... -> 0... */
    public static String normalize(String number) {
        if (number == null) return "";
        StringBuilder b = new StringBuilder();
        for (char ch : number.toCharArray()) if (Character.isDigit(ch)) b.append(ch);
        String s = b.toString();
        if (s.startsWith("00234")) s = s.substring(2);
        if (s.startsWith("234") && s.length() >= 12) s = "0" + s.substring(3);
        return s;
    }

    /**
     * A rule matches numbers that START WITH it.
     * '?' or 'x' = any one digit, '*' = any run of digits.
     */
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

    /** Returns the first rule that matches, or null. */
    public static String matchingRule(Context c, String rawNumber) {
        String n = normalize(rawNumber);
        if (n.isEmpty()) return null;
        for (String rule : rules(c)) {
            if (ruleMatches(rule, n)) return rule;
        }
        return null;
    }

    // ---------- log ----------

    public static synchronized void log(Context c, String number, String reason) {
        String when = new SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(new Date());
        String entry = when + "  •  " + (number == null || number.isEmpty() ? "Hidden number" : number)
                + "  •  " + reason;
        List<String> l = logEntries(c);
        l.add(0, entry.replace("\n", " "));
        while (l.size() > MAX_LOG) l.remove(l.size() - 1);
        prefs(c).edit().putString(K_LOG, String.join("\n", l)).apply();
    }

    public static List<String> logEntries(Context c) {
        List<String> out = new ArrayList<>();
        String raw = prefs(c).getString(K_LOG, "");
        for (String s : raw.split("\n")) if (!s.trim().isEmpty()) out.add(s);
        return out;
    }

    public static void clearLog(Context c) {
        prefs(c).edit().remove(K_LOG).apply();
    }
}
