package ma.daret.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.*;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.LongConsumer;
import java.util.function.IntConsumer;

public abstract class ScreenActivity extends Activity {
    protected DaretDatabase db;
    protected LinearLayout body;
    protected long userId;
    private final ArrayList<SimpleCursorAdapter> adapters = new ArrayList<>();
    private static final ExecutorService AUTH = Executors.newSingleThreadExecutor();
    private boolean busy;
    protected interface DbTask { long run(DaretDatabase database); }
    protected void authWork(DbTask task, LongConsumer done) {
        if (busy) return;
        busy = true;
        AUTH.execute(() -> {
            DaretDatabase worker = new DaretDatabase(getApplicationContext());
            try {
                long result = task.run(worker);
                runOnUiThread(() -> { busy = false; if (!isFinishing() && !isDestroyed()) done.accept(result); });
            } catch (RuntimeException e) {
                runOnUiThread(() -> {
                    busy = false;
                    if (!isFinishing() && !isDestroyed()) message(e instanceof android.database.sqlite.SQLiteConstraintException
                            ? "Cette adresse e-mail est déjà utilisée." : "Opération impossible. Vérifiez les informations.");
                });
            } finally { worker.close(); }
        });
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            View content = findViewById(android.R.id.content);
            content.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
            content.requestApplyInsets();
        }
        db = new DaretDatabase(this);
        userId = getSharedPreferences("session", MODE_PRIVATE).getLong("user_id", -1);
    }

    protected boolean requireSession() {
        if (userId > 0) return true;
        startActivity(new Intent(this, LoginActivity.class));
        finish();
        return false;
    }

    protected void shell(String title, boolean back, int nav) {
        setContentView(R.layout.activity_shell);
        body = findViewById(R.id.shell_body);
        if (nav == 1 || nav == 2) findViewById(R.id.shell_toolbar).setVisibility(View.GONE);
        if (back) {
            TextView barTitle = findViewById(R.id.shell_title);
            barTitle.setGravity(Gravity.CENTER);
            findViewById(R.id.shell_brand).setVisibility(View.INVISIBLE);
        }
        if (nav == 0) {
            ImageView brand = findViewById(R.id.shell_brand);
            ViewGroup toolbar = findViewById(R.id.shell_toolbar);
            toolbar.removeView(brand);
            toolbar.addView(brand, 0, new LinearLayout.LayoutParams(dp(38), dp(38)));
        }
        ((TextView)findViewById(R.id.shell_title)).setText(title);
        View backButton = findViewById(R.id.shell_back);
        backButton.setVisibility(back ? View.VISIBLE : View.GONE);
        backButton.setOnClickListener(v -> finish());
        LinearLayout bar = findViewById(R.id.shell_nav);
        if (nav >= 0) {
            bar.setVisibility(View.VISIBLE);
            String[] labels = {"Accueil", "Groupes", "Profil"};
            int[] icons = {R.drawable.ic_nav_home, R.drawable.ic_nav_groups, R.drawable.ic_nav_user};
            Class<?>[] screens = {DashboardActivity.class, GroupsActivity.class, ProfileActivity.class};
            for (int i = 0; i < labels.length; i++) {
                LinearLayout item = new LinearLayout(this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER);
                int tint = getColor(i == nav ? R.color.daret_gold : R.color.daret_muted);
                View indicator = new View(this);
                indicator.setBackground(surface(R.color.daret_gold, R.color.daret_gold, 2));
                indicator.setVisibility(i == nav ? View.VISIBLE : View.INVISIBLE);
                item.addView(indicator, new LinearLayout.LayoutParams(dp(22), dp(2)));
                ImageView icon = new ImageView(this);
                icon.setImageResource(icons[i]); icon.setColorFilter(tint);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(22), dp(22));
                ip.topMargin = dp(3); item.addView(icon, ip);
                TextView label = text(labels[i], 11, i == nav ? R.color.daret_gold : R.color.daret_muted, true);
                label.setGravity(Gravity.CENTER); item.addView(label);
                item.setContentDescription(labels[i]);
                Class<?> destination = screens[i];
                int index = i;
                item.setOnClickListener(v -> {
                    if (index != nav) { startActivity(new Intent(this, destination)); finish(); }
                });
                bar.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
            }
        }
    }

    protected int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    protected TextView text(String value, int size, int color, boolean medium) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(getColor(color));
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }
    protected void add(View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top); body.addView(v, p);
    }
    protected void heading(String title, String subtitle) {
        TextView h = text(title, 32, R.color.daret_text, true);
        h.setLetterSpacing(-.035f); add(h, 0);
        add(text(subtitle, 15, R.color.daret_muted, false), 5);
    }
    protected void section(String title) { add(text(title, 19, R.color.daret_text, true), 22); }
    protected GradientDrawable surface(int fill, int border, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(getColor(fill)); d.setCornerRadius(dp(radius)); d.setStroke(dp(1), getColor(border));
        return d;
    }
    protected LinearLayout card(String title, String subtitle) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.setBackground(surface(R.color.daret_surface, R.color.daret_border, 16));
        box.addView(text(title, 16, R.color.daret_text, true));
        TextView sub = text(subtitle, 13, R.color.daret_muted, false);
        sub.setPadding(0, dp(5), 0, 0); box.addView(sub); add(box, 12);
        return box;
    }
    protected LinearLayout financialCard(String kicker, String amount, String footer) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(16), dp(18), dp(16));
        box.setBackground(new ZelligePanelDrawable(getResources(), true));
        TextView label = text(kicker, 11, R.color.daret_gold, true);
        label.setLetterSpacing(.14f); box.addView(label);
        TextView value = text(amount, 30, R.color.daret_gold, true);
        value.setLetterSpacing(-.035f); value.setPadding(0, dp(5), 0, dp(9)); box.addView(value);
        View rule = new View(this); rule.setBackgroundColor(0xff514324);
        box.addView(rule, new LinearLayout.LayoutParams(-1, dp(1)));
        TextView detail = text(footer, 13, R.color.daret_text, false);
        detail.setPadding(0, dp(9), 0, 0); box.addView(detail);
        add(box, 18);
        return box;
    }
    protected LinearLayout vertical() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }
    protected void fieldIcon(int viewId, int drawableId) {
        TextView field = findViewById(viewId);
        android.graphics.drawable.Drawable icon = getDrawable(drawableId).mutate();
        icon.setBounds(0, 0, dp(20), dp(20));
        field.setCompoundDrawablesRelative(icon, null, null, null);
        field.setCompoundDrawablePadding(dp(12));
    }
    protected void hero(int drawable) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(drawable);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(84), dp(84));
        p.gravity = Gravity.CENTER_HORIZONTAL; p.topMargin = dp(12); p.bottomMargin = dp(18);
        body.addView(icon, p);
    }
    protected void centeredHeading(String title, String subtitle) {
        TextView h = text(title, 28, R.color.daret_text, true);
        h.setGravity(Gravity.CENTER); add(h, 0);
        TextView sub = text(subtitle, 15, R.color.daret_muted, false);
        sub.setGravity(Gravity.CENTER); add(sub, 8);
    }
    protected LinearLayout horizontal() {
        LinearLayout v = new LinearLayout(this);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    protected TextView badge(String label, boolean active) {
        TextView t = text(label, 11, active ? R.color.daret_green : R.color.daret_gold, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(active ? 0xff1a3324 : 0xff352b15);
        bg.setCornerRadius(dp(12));
        t.setBackground(bg);
        return t;
    }
    protected void progress(LinearLayout parent, int value, int max) {
        LinearLayout labels = horizontal();
        TextView caption = text("Progression du cycle", 12, R.color.daret_muted, false);
        labels.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
        labels.addView(text("Tour " + value + "/" + max, 12, R.color.daret_gold, true));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14); parent.addView(labels, lp);
        android.widget.FrameLayout track = new android.widget.FrameLayout(this);
        track.setBackground(surface(R.color.daret_track, R.color.daret_track, 8));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, dp(6));
        tp.topMargin = dp(7); parent.addView(track, tp);
        if (max > 0 && value > 0) {
            track.post(() -> {
                View fill = new View(this);
                fill.setBackground(surface(R.color.daret_gold, R.color.daret_gold, 8));
                track.addView(fill, new FrameLayout.LayoutParams(
                        Math.max(dp(6), track.getWidth() * Math.min(value, max) / max), -1));
            });
        }
    }
    protected void groupCards(Cursor cursor, boolean compact) {
        try (Cursor c = cursor) {
            if (!c.moveToFirst()) {
                add(text("Aucun groupe pour le moment.", 14, R.color.daret_muted, false), 12);
                return;
            }
            do {
                long id = c.getLong(c.getColumnIndexOrThrow("_id"));
                String name = c.getString(c.getColumnIndexOrThrow("title"));
                int count = c.getInt(c.getColumnIndexOrThrow("member_count"));
                int capacity = c.getInt(c.getColumnIndexOrThrow("capacity"));
                long amount = c.getLong(c.getColumnIndexOrThrow("amount"));
                int cycle = db.currentCycle(id);
                LinearLayout box = vertical();
                box.setPadding(dp(16), dp(15), dp(16), dp(15));
                box.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x33f5c447),
                        new ZelligePanelDrawable(getResources(), false), null));
                LinearLayout top = horizontal();
                ImageView emblem = new ImageView(this);
                emblem.setImageResource(R.drawable.ic_daret);
                emblem.setBackground(surface(R.color.daret_bg, R.color.daret_border_gold, 13));
                emblem.setPadding(dp(5), dp(5), dp(5), dp(5));
                top.addView(emblem, new LinearLayout.LayoutParams(dp(46), dp(46)));
                LinearLayout names = vertical();
                names.addView(text(name, 17, R.color.daret_text, true));
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
                bp.topMargin = dp(3);
                names.addView(badge(count == capacity ? "Actif" : "En attente", count == capacity), bp);
                LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
                np.setMarginStart(dp(12)); top.addView(names, np);
                top.addView(text("›", 25, R.color.daret_gold, true));
                box.addView(top);
                if (!compact) {
                    LinearLayout stats = horizontal();
                    stats.addView(stat(R.drawable.ic_people, "Membres", count + " / " + capacity), new LinearLayout.LayoutParams(0, -2, 1));
                    View divider = new View(this);
                    divider.setBackgroundColor(getColor(R.color.daret_border));
                    stats.addView(divider, new LinearLayout.LayoutParams(dp(1), dp(34)));
                    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1);
                    sp.setMarginStart(dp(12)); stats.addView(stat(R.drawable.ic_wallet, "Contribution", money(amount)), sp);
                    LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
                    sl.topMargin = dp(14); box.addView(stats, sl);
                }
                progress(box, cycle, capacity);
                box.setOnClickListener(v -> openGroup(GroupDetailActivity.class, id));
                add(box, 12);
            } while (c.moveToNext());
        }
    }
    private LinearLayout stat(int icon, String label, String value) {
        LinearLayout row = horizontal();
        ImageView image = new ImageView(this);
        image.setImageResource(icon);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(21), dp(21));
        ip.setMarginEnd(dp(8)); row.addView(image, ip);
        LinearLayout v = vertical();
        v.addView(text(label, 11, R.color.daret_muted, false));
        v.addView(text(value, 14, R.color.daret_text, true));
        row.addView(v);
        return row;
    }
    protected Button action(String label, boolean primary, Runnable run) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false); b.setTextSize(15);
        b.setTextColor(getColor(primary ? R.color.daret_bg : R.color.daret_gold));
        b.setBackgroundResource(primary ? R.drawable.bg_gold_button : R.drawable.bg_outline_button);
        b.setStateListAnimator(null);
        b.setOnClickListener(v -> run.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(52)); p.topMargin = dp(12); body.addView(b, p);
        return b;
    }
    protected void form(int layout) { getLayoutInflater().inflate(layout, body, true); }
    protected void list(Cursor cursor) {
        SimpleCursorAdapter adapter = new SimpleCursorAdapter(this, R.layout.item_daret_row, cursor,
                new String[]{"title", "subtitle"}, new int[]{R.id.row_title, R.id.row_subtitle}, 0);
        adapters.add(adapter);
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setAdapter(adapter);
        int count = cursor.getCount();
        if (count == 0) { add(text("Aucun élément pour le moment.", 14, R.color.daret_muted, false), 12); return; }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(76 * count));
        p.topMargin = dp(8); body.addView(list, p);
        // These lists display members and their status. Group navigation uses groupCards.
        list.setClickable(false);
        list.setFocusable(false);
    }
    protected void onRowSelected(long id) {}
    protected void cyclePicker(int max, int selected, IntConsumer onChange) {
        if (max < 1) return;
        String[] labels = new String[max];
        for (int i = 0; i < max; i++) labels[i] = "Cycle " + (i + 1);
        Spinner picker = new Spinner(this);
        ArrayAdapter<String> choices = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        picker.setAdapter(choices);
        picker.setBackground(surface(R.color.daret_surface, R.color.daret_border, 12));
        picker.setSelection(Math.max(0, Math.min(max - 1, selected - 1)));
        add(picker, 14);
        picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { onChange.accept(position + 1); }
        });
    }
    protected void clearContent() {
        for (SimpleCursorAdapter adapter : adapters) adapter.changeCursor(null);
        adapters.clear(); body.removeAllViews();
    }
    protected String money(long cents) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.FRANCE);
        f.setMinimumFractionDigits(cents % 100 == 0 ? 0 : 2); f.setMaximumFractionDigits(2);
        return f.format(BigDecimal.valueOf(cents, 2)) + " MAD";
    }
    protected String field(int id) { return ((EditText)findViewById(id)).getText().toString().trim(); }
    protected void message(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    protected void alert(String title, String text, Runnable confirm) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(text)
            .setPositiveButton("Confirmer", (d,w) -> confirm.run()).setNegativeButton("Annuler", null).show();
    }
    protected void open(Class<?> cls) { startActivity(new Intent(this, cls)); }
    protected void openGroup(Class<?> cls, long group) {
        startActivity(new Intent(this, cls).putExtra("group_id", group));
    }
    protected long groupId() { return getIntent().getLongExtra("group_id", -1); }
    protected void signIn(long id) {
        getSharedPreferences("session", MODE_PRIVATE).edit().putLong("user_id", id).apply();
        String invite = getSharedPreferences("pending_invite", MODE_PRIVATE).getString("code", null);
        getSharedPreferences("pending_invite", MODE_PRIVATE).edit().clear().apply();
        startActivity(new Intent(this, DashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        if (invite != null) startActivity(new Intent(this, JoinGroupActivity.class)
                .setData(android.net.Uri.parse("daret://join?code=" + android.net.Uri.encode(invite))));
        finish();
    }
    protected void signOut() {
        Reminders.cancel(this);
        getSharedPreferences("session", MODE_PRIVATE).edit().clear().apply();
        startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
    @Override protected void onDestroy() {
        for (SimpleCursorAdapter adapter : adapters) adapter.changeCursor(null);
        if (db != null) db.close();
        super.onDestroy();
    }
}
