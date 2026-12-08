package com.motabuilds.callblock;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_ROLE = 1;
    private static final int REQ_CONTACTS = 2;

    private static final int RED = Color.parseColor("#C62828");
    private static final int GREEN = Color.parseColor("#2E7D32");

    private LinearLayout root;
    private TextView statusText;
    private Button roleButton;
    private LinearLayout rulesBox;
    private LinearLayout logBox;
    private TextView testResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Store.seedIfNeeded(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    // ---------------- UI ----------------

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(18);
        root.setPadding(p, p, p, dp(40));
        scroll.addView(root);
        setContentView(scroll);

        TextView title = text("CallBlock", 26, true);
        root.addView(title);
        root.addView(text("Block spam calls by number pattern", 14, false));

        // Status card
        LinearLayout status = card();
        statusText = text("", 16, true);
        status.addView(statusText);
        roleButton = button("Turn on protection");
        roleButton.setOnClickListener(v -> requestRole());
        status.addView(roleButton);
        Switch enabled = toggle("Blocking on", Store.K_ENABLED);
        status.addView(enabled);
        root.addView(status);

        // Add rule
        LinearLayout add = card();
        add.addView(text("Block numbers starting with…", 16, true));
        add.addView(small("Type the start of the number. Example: 0201414 blocks 02014141649, "
                + "02014141553 and every other number that starts that way. "
                + "Use ? for any one digit and * for any digits."));
        EditText input = new EditText(this);
        input.setHint("e.g. 0201414");
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setSingleLine(true);
        add.addView(input);
        Button addBtn = button("Add block rule");
        addBtn.setOnClickListener(v -> {
            String rule = Store.cleanRule(input.getText().toString());
            if (rule == null) {
                toast("Enter at least 3 digits");
                return;
            }
            if (Store.addRule(this, rule)) {
                input.setText("");
                toast("Blocking numbers starting with " + rule);
                refresh();
            } else {
                toast("That rule is already there");
            }
        });
        add.addView(addBtn);
        root.addView(add);

        // Rules list
        LinearLayout rulesCard = card();
        rulesCard.addView(text("Your block rules", 16, true));
        rulesBox = new LinearLayout(this);
        rulesBox.setOrientation(LinearLayout.VERTICAL);
        rulesCard.addView(rulesBox);
        root.addView(rulesCard);

        // Tester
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

        // Options
        LinearLayout opts = card();
        opts.addView(text("Options", 16, true));
        opts.addView(toggle("Never block my saved contacts", Store.K_ALLOW_CONTACTS));
        opts.addView(toggle("Block hidden / private numbers", Store.K_BLOCK_HIDDEN));
        opts.addView(toggle("Block everyone not in my contacts (strict)", Store.K_BLOCK_UNKNOWN));
        opts.addView(toggle("Keep blocked calls out of the phone's call log", Store.K_HIDE_FROM_LOG));
        root.addView(opts);

        // Log
        LinearLayout logCard = card();
        LinearLayout logHead = new LinearLayout(this);
        logHead.setOrientation(LinearLayout.HORIZONTAL);
        logHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView logTitle = text("Blocked calls", 16, true);
        logHead.addView(logTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button clear = button("Clear");
        clear.setOnClickListener(v -> {
            Store.clearLog(this);
            refresh();
        });
        logHead.addView(clear);
        logCard.addView(logHead);
        logBox = new LinearLayout(this);
        logBox.setOrientation(LinearLayout.VERTICAL);
        logCard.addView(logBox);
        root.addView(logCard);
    }

    private void refresh() {
        boolean role = hasRole();
        boolean on = Store.getFlag(this, Store.K_ENABLED);
        if (!role) {
            statusText.setText("Protection is OFF — tap the button and choose CallBlock");
            statusText.setTextColor(RED);
            roleButton.setVisibility(View.VISIBLE);
        } else if (!on) {
            statusText.setText("Blocking is paused");
            statusText.setTextColor(RED);
            roleButton.setVisibility(View.GONE);
        } else {
            statusText.setText("Protection is ON");
            statusText.setTextColor(GREEN);
            roleButton.setVisibility(View.GONE);
        }

        rulesBox.removeAllViews();
        List<String> rules = Store.rules(this);
        if (rules.isEmpty()) rulesBox.addView(small("No rules yet."));
        for (String rule : rules) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = text(rule + "…", 17, false);
            t.setTypeface(Typeface.MONOSPACE);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button rm = button("Remove");
            rm.setOnClickListener(v -> {
                Store.removeRule(this, rule);
                refresh();
            });
            row.addView(rm);
            rulesBox.addView(row);
        }

        logBox.removeAllViews();
        List<String> log = Store.logEntries(this);
        if (log.isEmpty()) logBox.addView(small("Nothing blocked yet."));
        int shown = 0;
        for (String e : log) {
            if (shown++ >= 100) break;
            TextView t = small(e);
            t.setPadding(0, dp(6), 0, dp(6));
            logBox.addView(t);
        }
    }

    // ---------------- role & permissions ----------------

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

    private void askContactsIfNeeded() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_CONTACTS);
        }
    }

    // ---------------- helpers ----------------

    private Switch toggle(String label, String key) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(15);
        s.setPadding(0, dp(10), 0, dp(10));
        s.setChecked(Store.getFlag(this, key));
        s.setOnCheckedChangeListener((b, checked) -> {
            Store.setFlag(this, key, checked);
            if (checked && (key.equals(Store.K_ALLOW_CONTACTS) || key.equals(Store.K_BLOCK_UNKNOWN))) {
                askContactsIfNeeded();
            }
            if (statusText != null) refresh();
        });
        return s;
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
