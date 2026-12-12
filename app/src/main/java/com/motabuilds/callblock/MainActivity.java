package com.motabuilds.callblock;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_ROLE = 1;
    private static final int REQ_CONTACTS = 2;
    private static final int REQ_CALL_LOG = 3;
    private static final int REQ_CLEAN = 4;
    private boolean askedLogThisSession = false;

    private static final int RED = Color.parseColor("#C62828");
    private static final int GREEN = Color.parseColor("#2E7D32");
    private static final int GOLD = Color.parseColor("#B8860B");

    private TextView statusText;
    private Button roleButton;
    private TextView statsText;
    private LinearLayout proCard;
    private TextView proPrice;
    private LinearLayout suggestBox;
    private LinearLayout rulesBox;
    private TextView rulesCount;
    private LinearLayout logBox;
    private TextView testResult;
    private LinearLayout adBox;
    private final List<Switch> proSwitches = new ArrayList<>();
    private final List<String> proKeys = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Store.seedIfNeeded(this);
        buildUi();
        Monetization.init(this, this::onProChanged);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Monetization.refresh(this);
        refresh();
        if (CallLogImport.available() && Store.getFlag(this, Store.K_HIDE_FROM_LOG)) {
            if (CallLogImport.canClean(this)) {
                new Thread(() -> CallLogImport.cleanBlocked(getApplicationContext())).start();
            } else if (!askedLogThisSession && hasRole()) {
                askedLogThisSession = true;
                askCallLogAccess(REQ_CLEAN);
            }
        }
    }

    @Override
    protected void onDestroy() {
        Monetization.destroy();
        super.onDestroy();
    }

    private void onProChanged() {
        Monetization.addBanner(this, adBox);
        refresh();
    }

    // ================= UI =================

    private void buildUi() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars());
                top = i.top;
                bottom = i.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, top, 0, bottom);
            return insets;
        });

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(18);
        root.setPadding(p, p, p, dp(32));
        scroll.addView(root);
        outer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        adBox = new LinearLayout(this);
        adBox.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.addView(adBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(outer);

        root.addView(text("CallBlock", 26, true));
        root.addView(small("Stops spam calls before your phone rings"));

        // ---- Status + stats
        LinearLayout status = card();
        statusText = text("", 16, true);
        status.addView(statusText);
        statsText = text("", 14, false);
        status.addView(statsText);
        roleButton = button("Turn on protection");
        roleButton.setOnClickListener(v -> requestRole());
        status.addView(roleButton);
        status.addView(toggle("Blocking on", Store.K_ENABLED, false));
        root.addView(status);

        // ---- Pro upsell (Play build only)
        proCard = card();
        TextView proTitle = text("★ CallBlock Pro", 17, true);
        proTitle.setTextColor(GOLD);
        proCard.addView(proTitle);
        proCard.addView(small("• Auto-blocks numbers that keep calling\n"
                + "• Auto-blocks rotating number series (robocallers)\n"
                + "• Night mode: silence unknown callers 10pm–7am\n"
                + "• Strict mode: only your contacts can ring\n"
                + "• Unlimited block rules\n"
                + "• No ads"));
        proPrice = text("", 15, true);
        proCard.addView(proPrice);
        Button buy = button("Go Pro");
        buy.setOnClickListener(v -> Monetization.buyPro(this));
        proCard.addView(buy);
        root.addView(proCard);

        // ---- Suggestions
        LinearLayout sug = card();
        sug.addView(text("Suggested blocks", 16, true));
        sug.addView(small("Unknown numbers that keep calling you, and number series that look automated."));
        suggestBox = new LinearLayout(this);
        suggestBox.setOrientation(LinearLayout.VERTICAL);
        sug.addView(suggestBox);
        if (CallLogImport.available()) {
            Button scan = button("Scan my call log (last 30 days)");
            scan.setOnClickListener(v -> scanCallLog());
            sug.addView(scan);
        }
        root.addView(sug);

        // ---- Add rule
        LinearLayout add = card();
        add.addView(text("Block numbers starting with…", 16, true));
        add.addView(small("Type the start of the number. 0201414 blocks 02014141649, 02014141553 and "
                + "every other number that starts that way. ? = any one digit, * = any digits. "
                + "A full number blocks just that number."));
        EditText input = new EditText(this);
        input.setHint("e.g. 0201414");
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setSingleLine(true);
        add.addView(input);
        Button addBtn = button("Add block rule");
        addBtn.setOnClickListener(v -> {
            if (addRuleChecked(input.getText().toString())) input.setText("");
        });
        add.addView(addBtn);
        root.addView(add);

        // ---- Rules
        LinearLayout rulesCard = card();
        rulesCount = text("Your block rules", 16, true);
        rulesCard.addView(rulesCount);
        rulesBox = new LinearLayout(this);
        rulesBox.setOrientation(LinearLayout.VERTICAL);
        rulesCard.addView(rulesBox);
        root.addView(rulesCard);

        // ---- Tester
        LinearLayout test = card();
        test.addView(text("Test a number", 16, true));
        EditText testInput = new EditText(this);
        testInput.setHint("Paste a number");
        testInput.setInputType(InputType.TYPE_CLASS_PHONE);
        testInput.setSingleLine(true);
        test.addView(testInput);
        Button testBtn = button("Would it be blocked?");
        testResult = text("", 15, true);
        testBtn.setOnClickListener(v -> {
            String n = testInput.getText().toString();
            if (Store.normalize(n).isEmpty()) {
                testResult.setText("");
                return;
            }
            String rule = Store.matchingRule(this, n);
            if (rule != null) {
                testResult.setText("BLOCKED by rule " + rule);
                testResult.setTextColor(RED);
            } else {
                testResult.setText("Allowed (no rule matches)");
                testResult.setTextColor(GREEN);
            }
        });
        test.addView(testBtn);
        test.addView(testResult);
        root.addView(test);

        // ---- Options
        LinearLayout opts = card();
        opts.addView(text("Protection", 16, true));
        opts.addView(toggle("Never block my saved contacts", Store.K_ALLOW_CONTACTS, false));
        opts.addView(toggle("Block hidden / private numbers", Store.K_BLOCK_HIDDEN, false));
        opts.addView(toggle("Auto-block numbers that keep calling (3× in a day) and rotating series ★",
                Store.K_AUTO_REPEAT, true));
        opts.addView(toggle("Night mode: block unknown numbers 10pm–7am ★", Store.K_NIGHT, true));
        opts.addView(toggle("Strict: block everyone not in my contacts ★", Store.K_BLOCK_UNKNOWN, true));
        if (CallLogImport.available()) {
            // Android always logs blocked calls; only the direct APK may delete them afterwards.
            opts.addView(toggle("Remove blocked calls from the phone's call log", Store.K_HIDE_FROM_LOG, false));
        }
        root.addView(opts);

        // ---- Backup
        LinearLayout backup = card();
        backup.addView(text("Backup & share rules", 16, true));
        backup.addView(small("Send your rules to WhatsApp, email or Drive, or paste rules a friend sent you."));
        LinearLayout row = new LinearLayout(this);
        Button exp = button("Export");
        exp.setOnClickListener(v -> exportRules());
        Button imp = button("Import");
        imp.setOnClickListener(v -> importRules());
        row.addView(exp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(imp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        backup.addView(row);
        root.addView(backup);

        // ---- Log
        LinearLayout logCard = card();
        LinearLayout logHead = new LinearLayout(this);
        logHead.setGravity(Gravity.CENTER_VERTICAL);
        logHead.addView(text("Blocked calls", 16, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button clear = button("Clear");
        clear.setOnClickListener(v -> {
            Store.clearLog(this);
            refresh();
        });
        logHead.addView(clear);
        logCard.addView(logHead);
        if (CallLogImport.available()) {
            Button clean = button("Remove blocked calls from phone's call log now");
            clean.setOnClickListener(v -> {
                if (!CallLogImport.canClean(this)) {
                    askCallLogAccess(REQ_CLEAN);
                    return;
                }
                cleanNow();
            });
            logCard.addView(clean);
        }
        logBox = new LinearLayout(this);
        logBox.setOrientation(LinearLayout.VERTICAL);
        logCard.addView(logBox);
        root.addView(logCard);

        root.addView(small("CallBlock by MOTA BUILDS • v" + BuildConfig.VERSION_NAME));
        Monetization.addBanner(this, adBox);
    }

    private void refresh() {
        boolean role = hasRole();
        boolean on = Store.getFlag(this, Store.K_ENABLED);
        boolean pro = Pro.isPro(this);
        if (!role) {
            statusText.setText("Protection is OFF. Tap the button and choose CallBlock.");
            statusText.setTextColor(RED);
            roleButton.setVisibility(View.VISIBLE);
        } else if (!on) {
            statusText.setText("Blocking is paused");
            statusText.setTextColor(RED);
            roleButton.setVisibility(View.GONE);
        } else {
            statusText.setText(pro && Monetization.canBuy() ? "Protection is ON  ★ Pro" : "Protection is ON");
            statusText.setTextColor(GREEN);
            roleButton.setVisibility(View.GONE);
        }
        long now = System.currentTimeMillis();
        statsText.setText("Blocked today: " + Store.blockedSince(this, Store.startOfToday())
                + "   •   This week: " + Store.blockedSince(this, now - 7 * Store.DAY_MS)
                + "   •   All time: " + Store.totalBlocked(this));

        // Pro card
        proCard.setVisibility(Monetization.canBuy() && !pro ? View.VISIBLE : View.GONE);
        String price = Monetization.priceLabel();
        proPrice.setText(price);
        proPrice.setVisibility(price.isEmpty() ? View.GONE : View.VISIBLE);
        for (int i = 0; i < proSwitches.size(); i++) {
            Switch s = proSwitches.get(i);
            s.setOnCheckedChangeListener(null);
            s.setChecked(pro && Store.getFlag(this, proKeys.get(i)));
            attachToggle(s, proKeys.get(i), true);
        }

        // Suggestions
        suggestBox.removeAllViews();
        List<Store.Suggestion> sugs = Store.suggestions(this);
        if (sugs.isEmpty()) {
            suggestBox.addView(small(CallLogImport.available()
                    ? "No repeat callers yet. Tap \"Scan my call log\" to check the last 30 days."
                    : "No repeat callers yet. CallBlock learns from every unknown call from now on."));
        }
        for (Store.Suggestion s : sugs) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, dp(8), 0, dp(4));
            TextView t = text(s.title, 16, true);
            t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            item.addView(t);
            item.addView(small(s.detail));
            LinearLayout btns = new LinearLayout(this);
            Button block = button(s.rule.length() <= Store.SERIES_PREFIX_LEN ? "Block whole series" : "Block");
            block.setTextColor(RED);
            block.setOnClickListener(v -> {
                if (addRuleChecked(s.rule)) refresh();
            });
            Button ignore = button("Ignore");
            ignore.setOnClickListener(v -> {
                Store.dismiss(this, s.rule);
                refresh();
            });
            btns.addView(block);
            btns.addView(ignore);
            item.addView(btns);
            suggestBox.addView(item);
        }

        // Rules
        rulesBox.removeAllViews();
        List<String> rules = Store.rules(this);
        rulesCount.setText("Your block rules (" + rules.size()
                + (pro ? "" : " of " + Store.FREE_RULE_LIMIT + " free") + ")");
        if (rules.isEmpty()) rulesBox.addView(small("No rules yet."));
        for (String rule : rules) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = text(rule + "…", 17, false);
            t.setTypeface(Typeface.MONOSPACE);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button rm = button("Remove");
            rm.setOnClickListener(v -> {
                Store.removeRule(this, rule);
                refresh();
            });
            r.addView(rm);
            rulesBox.addView(r);
        }

        // Log
        logBox.removeAllViews();
        List<String> log = Store.logEntries(this);
        if (log.isEmpty()) logBox.addView(small("Nothing blocked yet."));
        for (int i = 0; i < log.size() && i < 100; i++) {
            TextView t = small(log.get(i));
            t.setPadding(0, dp(6), 0, dp(6));
            logBox.addView(t);
        }
    }

    // ================= actions =================

    private boolean addRuleChecked(String raw) {
        String rule = Store.cleanRule(raw);
        if (rule == null) {
            toast("Enter at least 3 digits");
            return false;
        }
        if (!Pro.isPro(this) && Store.rules(this).size() >= Store.FREE_RULE_LIMIT) {
            showUpsell("The free version blocks up to " + Store.FREE_RULE_LIMIT + " rules.");
            return false;
        }
        if (Store.addRule(this, rule)) {
            toast("Blocking numbers starting with " + rule);
            refresh();
            return true;
        }
        toast("That rule is already there");
        return false;
    }

    private void scanCallLog() {
        if (!CallLogImport.hasPermission(this)) {
            requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG}, REQ_CALL_LOG);
            return;
        }
        int n = CallLogImport.run(this);
        toast(n == 0 ? "No new unknown calls found" : "Checked " + n + " calls from unknown numbers");
        refresh();
    }

    private void exportRules() {
        String body = "CallBlock rules (paste into CallBlock › Import):\n" + String.join("\n", Store.rules(this));
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "CallBlock rules");
        send.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(send, "Export rules"));
    }

    private void importRules() {
        EditText box = new EditText(this);
        box.setHint("Paste rules here");
        box.setMinLines(4);
        new AlertDialog.Builder(this)
                .setTitle("Import rules")
                .setView(box)
                .setPositiveButton("Import", (d, w) -> {
                    String text = box.getText().toString().replace("CallBlock rules (paste into CallBlock › Import):", "");
                    if (!Pro.isPro(this)) {
                        int room = Store.FREE_RULE_LIMIT - Store.rules(this).size();
                        if (room <= 0) {
                            showUpsell("The free version blocks up to " + Store.FREE_RULE_LIMIT + " rules.");
                            return;
                        }
                    }
                    int n = Store.importRules(this, text);
                    toast("Imported " + n + " new rule" + (n == 1 ? "" : "s"));
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showUpsell(String why) {
        if (!Monetization.canBuy()) {
            toast(why);
            return;
        }
        String price = Monetization.priceLabel();
        new AlertDialog.Builder(this)
                .setTitle("★ CallBlock Pro")
                .setMessage(why + "\n\nPro adds unlimited rules, auto-blocking of repeat callers and "
                        + "robocall series, night mode, strict mode, and removes ads."
                        + (price.isEmpty() ? "" : "\n\n" + price))
                .setPositiveButton("Go Pro", (d, w) -> Monetization.buyPro(this))
                .setNegativeButton("Not now", null)
                .show();
    }

    // ================= role & permissions =================

    private boolean hasRole() {
        RoleManager rm = getSystemService(RoleManager.class);
        return rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)
                && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
    }

    private void requestRole() {
        RoleManager rm = getSystemService(RoleManager.class);
        if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            toast("This phone doesn't allow call-screening apps");
            return;
        }
        startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), REQ_ROLE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ROLE) {
            if (hasRole()) {
                toast("CallBlock is now protecting your calls");
                askContactsIfNeeded();
            } else {
                toast("Not set. On Samsung: Settings › Apps › Choose default apps › Caller ID & spam app › CallBlock");
            }
            refresh();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_CALL_LOG && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            scanCallLog();
        }
        if (requestCode == REQ_CLEAN) {
            if (CallLogImport.canClean(this)) {
                cleanNow();
            } else {
                toast("Allow Call logs for CallBlock: Settings › Apps › CallBlock › Permissions › Call logs");
            }
        }
    }

    private void askCallLogAccess(int req) {
        requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG,
                Manifest.permission.WRITE_CALL_LOG}, req);
    }

    private void cleanNow() {
        new Thread(() -> {
            int n = CallLogImport.cleanBlocked(getApplicationContext());
            runOnUiThread(() -> toast(n == 0 ? "Call log is already clean"
                    : "Removed " + n + " blocked call" + (n == 1 ? "" : "s") + " from your call log"));
        }).start();
    }

    private void askContactsIfNeeded() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_CONTACTS);
        }
    }

    // ================= helpers =================

    private Switch toggle(String label, String key, boolean proOnly) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(15);
        s.setPadding(0, dp(10), 0, dp(10));
        s.setChecked(Store.getFlag(this, key) && (!proOnly || Pro.isPro(this)));
        attachToggle(s, key, proOnly);
        if (proOnly) {
            proSwitches.add(s);
            proKeys.add(key);
        }
        return s;
    }

    private void attachToggle(Switch s, String key, boolean proOnly) {
        s.setOnCheckedChangeListener((b, checked) -> {
            if (checked && proOnly && !Pro.isPro(this)) {
                b.setChecked(false);
                showUpsell("This is a Pro feature.");
                return;
            }
            Store.setFlag(this, key, checked);
            if (checked && (key.equals(Store.K_ALLOW_CONTACTS) || key.equals(Store.K_BLOCK_UNKNOWN))) {
                askContactsIfNeeded();
            }
            if (statusText != null && key.equals(Store.K_ENABLED)) refresh();
        });
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        l.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(Color.argb(22, 128, 128, 128));
        l.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        l.setLayoutParams(lp);
        return l;
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(2), 0, dp(4));
        return t;
    }

    private TextView small(String s) {
        TextView t = text(s, 13, false);
        t.setAlpha(0.75f);
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
