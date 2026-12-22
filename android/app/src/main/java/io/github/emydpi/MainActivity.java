package io.github.emydpi;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int VPN = 7;
    private static final int MINT = 0xff60e3c3, WHITE = 0xfff2f6fa, GREY = 0xffa0b1c3;
    private static final String[] APPS = {"Discord", "Roblox"};
    private static final String[] METHODS = {
        "Otomatik", "tlsrecmid", "splitsni", "tlsrec", "split2", "tlsrec2", "multi"
    };
    private final Switch[] toggles = new Switch[2];
    private final ImageView[] icons = new ImageView[2];
    private SharedPreferences prefs;
    private TextView status, detail;
    private Spinner methods;
    private Button action;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("options", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            }
            return insets;
        });
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(22), dp(22), dp(24));
        scroll.addView(page);
        LinearLayout brand = row();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_logo);
        brand.addView(logo, dp(36), dp(36));
        TextView name = label("EMYDPI", 21, WHITE, true);
        name.setPadding(dp(10), 0, 0, 0);
        brand.addView(name, flexible());
        brand.addView(label("ANDROID   /   0.1", 11, GREY, true));
        page.addView(brand);
        status = label("", 30, WHITE, true);
        add(page, status, 32);
        detail = label("", 15, GREY, false);
        add(page, detail, 6);
        action = new Button(this);
        action.setAllCaps(false);
        action.setTextSize(17);
        action.setTypeface(Typeface.DEFAULT_BOLD);
        action.setOnClickListener(v -> toggle());
        add(page, action, 20);
        add(page, label("UYGULAMALAR", 12, MINT, true), 30);
        for (int i = 0; i < APPS.length; i++) {
            final int index = i;
            LinearLayout item = row();
            item.setPadding(dp(16), dp(12), dp(16), dp(12));
            item.setBackground(panel(0xff17212c));
            icons[i] = new ImageView(this);
            item.addView(icons[i], dp(32), dp(32));
            Switch button = new Switch(this);
            toggles[i] = button;
            button.setTextColor(WHITE);
            button.setTextSize(16);
            button.setMinHeight(dp(40));
            button.setPadding(dp(14), 0, 0, 0);
            button.setOnClickListener(view -> {
                prefs.edit().putBoolean(APPS[index], button.isChecked()).apply();
                refresh();
            });
            item.addView(button, flexible());
            add(page, item, 10);
        }
        add(page, label("BAĞLANTI YÖNTEMİ", 12, MINT, true), 24);
        methods = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, METHODS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        methods.setAdapter(adapter);
        methods.setMinimumHeight(dp(50));
        methods.setSelection(prefs.getInt("method", 0));
        methods.setContentDescription("Bağlantı yöntemi");
        add(page, methods, 6);
        TextView privacy = label("Yalnızca seçtiğin uygulamaların trafiği bu cihazda işlenir. "
            + "VPN’in DNS sorguları HTTPS üzerinden Cloudflare’a, gerekirse Google’a gider. "
            + "IP adresin gizlenmez. Android diğer VPN bağlantısını kesebilir.", 14, GREY, false);
        privacy.setLineSpacing(dp(3), 1);
        add(page, privacy, 18);
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        TunnelService.listener = this::refresh;
        refresh();
    }

    @Override protected void onPause() {
        TunnelService.listener = null;
        prefs.edit().putInt("method", methods.getSelectedItemPosition()).apply();
        super.onPause();
    }

    private int mask() {
        int result = 0;
        for (int i = 0; i < APPS.length; i++) {
            if (toggles[i].isChecked() && icons[i].getDrawable() != null) result |= 1 << i;
        }
        return result;
    }

    private void refresh() {
        boolean active = TunnelService.running, busy = TunnelService.pending;
        for (int i = 0; i < APPS.length; i++) {
            try {
                icons[i].setImageDrawable(getPackageManager().getApplicationIcon(TunnelService.PACKAGES[i]));
            } catch (PackageManager.NameNotFoundException e) {
                icons[i].setImageDrawable(null);
            }
            boolean installed = icons[i].getDrawable() != null;
            icons[i].setVisibility(installed ? View.VISIBLE : View.GONE);
            toggles[i].setText(APPS[i] + (installed ? "" : "  ·  Yüklü değil"));
            toggles[i].setEnabled(installed && !active && !busy);
            toggles[i].setChecked(installed && prefs.getBoolean(APPS[i], true));
        }
        methods.setEnabled(!active && !busy);
        status.setText(busy ? "Başlatılıyor…" : active ? "Yerel VPN açık" : "Yerel VPN kapalı");
        status.setTextColor(active ? MINT : WHITE);
        detail.setText(TunnelService.error != null ? TunnelService.error :
            active ? "Seçtiğin uygulamaları yeniden açabilirsin." :
            mask() == 0 ? "En az bir yüklü uygulama seç." : "Bağlanmak için Android’in VPN izni gerekir.");
        action.setText(active ? "Durdur" : "Başlat");
        action.setEnabled(!busy && (active || mask() != 0));
        action.setAlpha(action.isEnabled() ? 1f : 0.45f);
        action.setBackground(panel(active ? 0xff36222b : MINT));
        action.setTextColor(active ? 0xffffacb9 : 0xff09241f);
        action.setMinHeight(dp(56));
    }

    private void toggle() {
        if (TunnelService.running) {
            stopService(new Intent(this, TunnelService.class));
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 8);
            return;
        }
        try {
            Intent prompt = VpnService.prepare(this);
            if (prompt == null) connect();
            else startActivityForResult(prompt, VPN);
        } catch (ActivityNotFoundException | SecurityException e) {
            TunnelService.error = "Bu cihazda VPN izni alınamıyor.";
            refresh();
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        if (code == 8) toggle();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != VPN) return;
        if (result == RESULT_OK) connect();
        else TunnelService.error = "VPN izni verilmedi.";
    }

    private void connect() {
        if (mask() == 0 || TunnelService.pending || TunnelService.running) return;
        TunnelService.pending = true;
        TunnelService.error = null;
        try {
            startForegroundService(new Intent(this, TunnelService.class)
                .putExtra("mask", mask()).putExtra("method", methods.getSelectedItemPosition()));
        } catch (IllegalStateException | SecurityException e) {
            TunnelService.pending = false;
            TunnelService.error = "Android VPN hizmetini başlatamadı.";
        }
        refresh();
    }

    private int dp(int n) { return Math.round(getResources().getDisplayMetrics().density * n); }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout.LayoutParams flexible() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }

    private GradientDrawable panel(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(16));
        return bg;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
}
