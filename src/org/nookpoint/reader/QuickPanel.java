package org.nookpoint.reader;

import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.StateListDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/**
 * Quick settings without leaving the app: battery level, Wi-Fi on/off and saved networks, airplane mode,
 * auto-rotate, screen sleep time and brightness. Drawn in the app's own style; refreshes live.
 */
class QuickPanel {
    private static final int[] TIMEOUTS = {15000, 30000, 60000, 120000, 300000, 600000, 1800000};

    private final Activity act;
    private final Runnable onClose;
    private LinearLayout body;
    private BroadcastReceiver rx;
    private boolean showing;

    private QuickPanel(Activity a, Runnable onClose) {
        this.act = a;
        this.onClose = onClose;
    }

    // ------------------------------------------------------------------ system state (also used by the home screen)

    /** {percent, status} where status is the Android battery status (2 = charging, 5 = full). */
    static int[] battery(Context c) {
        int pct = 0, st = 1;
        try {
            Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i != null) {
                int lvl = i.getIntExtra("level", 0), scale = i.getIntExtra("scale", 100);
                pct = scale > 0 ? lvl * 100 / scale : 0;
                st = i.getIntExtra("status", 1);
            }
        } catch (Throwable t) {
            Diag.e("battery", t);
        }
        return new int[]{pct, st};
    }

    private static WifiManager wifi(Context c) {
        return (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    /** True when Wi-Fi is on or turning on. */
    static boolean wifiOn(Context c) {
        try {
            int s = wifi(c).getWifiState();
            return s == WifiManager.WIFI_STATE_ENABLED || s == WifiManager.WIFI_STATE_ENABLING;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String clean(String ssid) {
        if (ssid == null) return "";
        if (ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) return ssid.substring(1, ssid.length() - 1);
        return ssid;
    }

    // ------------------------------------------------------------------ show

    /** Opens the panel; onClose (may be null) runs when it is closed. */
    static void show(Activity a, Runnable onClose) {
        new QuickPanel(a, onClose).open();
    }

    private void open() {
        ScrollView sv = new ScrollView(act);
        body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body, new LinearLayout.LayoutParams(Ui.FILL, Ui.WRAP));
        sv.setLayoutParams(new LinearLayout.LayoutParams(Ui.FILL, 540));
        showing = true;
        update();
        Dialog d = Dlg.custom(act, T.t("Quick settings"), sv,
                new String[]{T.t("Networks"), T.t("System"), T.t("Close")},
                new Runnable[]{new Runnable() {
                    public void run() { networks(act, onClose); }
                }, new Runnable() {
                    public void run() {
                        try {
                            act.startActivity(new Intent(Settings.ACTION_SETTINGS));
                        } catch (Throwable t) {
                            Diag.e("system settings", t);
                            Toast.makeText(act, T.t("Cannot open this app"), Toast.LENGTH_SHORT).show();
                        }
                    }
                }, null});
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) {
                showing = false;
                if (rx != null) {
                    try { act.unregisterReceiver(rx); } catch (Throwable t) { }
                    rx = null;
                }
                if (onClose != null) onClose.run();
            }
        });
        rx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) { update(); }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        f.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        try { act.registerReceiver(rx, f); } catch (Throwable t) { Diag.e("quick panel receiver", t); rx = null; }
    }

    // ------------------------------------------------------------------ settings helpers

    private int getInt(String name, int def) {
        try {
            return Settings.System.getInt(act.getContentResolver(), name, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private boolean putInt(String name, int v) {
        try {
            Settings.System.putInt(act.getContentResolver(), name, v);
            return true;
        } catch (Throwable t) {
            Diag.e("setting " + name, t);
            Toast.makeText(act, T.t("Not allowed on this device"), Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private String timeoutLabel(int ms) {
        return ms < 60000 ? (ms / 1000) + " " + T.t("s") : (ms / 60000) + " " + T.t("min");
    }

    // ------------------------------------------------------------------ content

    private void update() {
        if (!showing || body == null) return;
        body.removeAllViews();

        // ---- battery
        int[] b = battery(act);
        int pct = b[0];
        boolean charging = b[1] == 2;
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(18, 14, 18, 16);
        card.setBackgroundDrawable(Ui.box(Color.WHITE, 2, 26));
        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        BatteryGlyph g = new BatteryGlyph(act);
        g.set(pct, charging);
        top.addView(g, new LinearLayout.LayoutParams(60, 30));
        TextView big = Ui.text(act, pct + "%", 38, true);
        big.setPadding(14, 0, 0, 0);
        top.addView(big, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        String state = b[1] == 5 ? T.t("Full") : (charging ? T.t("Charging") : T.t("On battery"));
        top.addView(Ui.muted(act, state, 19), new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        card.addView(top);
        Bar bar = new Bar(act);
        bar.set(pct / 100f);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.FILL, 16);
        bl.topMargin = 12;
        card.addView(bar, bl);
        body.addView(card, margins(10, 8, 10, 4));

        // ---- Wi-Fi / airplane mode
        body.addView(row(wifiTile(), airplaneTile()));

        // ---- auto-rotate / screen sleep
        boolean rot = getInt("accelerometer_rotation", 1) == 1;
        View rotTile = tile(UiArt.ROTATE, T.t("Auto-rotate"), T.t(rot ? "On" : "Off"), rot, new View.OnClickListener() {
            public void onClick(View v) {
                if (putInt("accelerometer_rotation", getInt("accelerometer_rotation", 1) == 1 ? 0 : 1)) update();
            }
        });
        int cur = getInt("screen_off_timeout", 60000);
        View sleepTile = tile(UiArt.TIMER, T.t("Screen sleep"), timeoutLabel(cur), false, new View.OnClickListener() {
            public void onClick(View v) { nextTimeout(); }
        });
        body.addView(row(rotTile, sleepTile));

        // ---- brightness
        body.addView(brightness(), margins(10, 4, 10, 10));
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int bt) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.FILL, Ui.WRAP);
        lp.setMargins(l, t, r, bt);
        return lp;
    }

    private View row(View a, View b) {
        LinearLayout r = new LinearLayout(act);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(6, 0, 6, 0);
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
        la.setMargins(4, 4, 4, 4);
        r.addView(a, la);
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
        lb.setMargins(4, 4, 4, 4);
        r.addView(b, lb);
        return r;
    }

    /** A square-ish switch: icon, name and state; black when on. */
    private View tile(int icon, String label, String state, boolean on, View.OnClickListener click) {
        LinearLayout t = new LinearLayout(act);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(16, 14, 16, 14);
        t.setClickable(true);
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_pressed}, Ui.box(0xFF777777, 2, 26));
        sl.addState(new int[]{}, Ui.box(on ? Ui.INK : Color.WHITE, 2, 26));
        t.setBackgroundDrawable(sl);
        IconView iv = new IconView(act, icon);
        iv.setInverted(on);
        t.addView(iv, new LinearLayout.LayoutParams(38, 38));
        TextView l = Ui.text(act, label, 19, true);
        l.setTextColor(on ? Color.WHITE : Color.BLACK);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        l.setPadding(0, 8, 0, 0);
        t.addView(l);
        TextView s = Ui.text(act, state, 16, false);
        s.setTextColor(on ? 0xFFDDDDDD : Ui.MUTED);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(s);
        t.setOnClickListener(click);
        return t;
    }

    private View wifiTile() {
        int st = WifiManager.WIFI_STATE_UNKNOWN;
        String ssid = "";
        boolean linked = false;
        try {
            WifiManager wm = wifi(act);
            st = wm.getWifiState();
            if (st == WifiManager.WIFI_STATE_ENABLED) {
                ConnectivityManager cm = (ConnectivityManager) act.getSystemService(Context.CONNECTIVITY_SERVICE);
                NetworkInfo ni = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
                linked = ni != null && ni.isConnected();
                WifiInfo wi = wm.getConnectionInfo();
                if (linked && wi != null) ssid = clean(wi.getSSID());
            }
        } catch (Throwable t) {
            Diag.e("wifi state", t);
        }
        boolean on = st == WifiManager.WIFI_STATE_ENABLED || st == WifiManager.WIFI_STATE_ENABLING;
        String text;
        if (st == WifiManager.WIFI_STATE_ENABLING) text = T.t("Turning on\u2026");
        else if (st == WifiManager.WIFI_STATE_DISABLING) text = T.t("Turning off\u2026");
        else if (st == WifiManager.WIFI_STATE_ENABLED) text = linked ? (ssid.length() > 0 ? ssid : T.t("On")) : T.t("Not connected");
        else text = T.t("Off");
        return tile(UiArt.WIFI, "Wi-Fi", text, on, new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    WifiManager wm = wifi(act);
                    wm.setWifiEnabled(!wifiOn(act));
                } catch (Throwable t) {
                    Diag.e("wifi toggle", t);
                    Toast.makeText(act, T.t("Not allowed on this device"), Toast.LENGTH_SHORT).show();
                }
                update();
            }
        });
    }

    private View airplaneTile() {
        boolean on = getInt("airplane_mode_on", 0) == 1;
        return tile(UiArt.AIRPLANE, T.t("Airplane mode"), T.t(on ? "On" : "Off"), on, new View.OnClickListener() {
            public void onClick(View v) {
                boolean now = getInt("airplane_mode_on", 0) == 1;
                if (putInt("airplane_mode_on", now ? 0 : 1)) {
                    try {
                        Intent i = new Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED);
                        i.putExtra("state", !now);
                        act.sendBroadcast(i);
                    } catch (Throwable t) {
                        Diag.e("airplane broadcast", t);
                    }
                }
                update();
            }
        });
    }

    private void nextTimeout() {
        int cur = getInt("screen_off_timeout", 60000), next = TIMEOUTS[0];
        for (int i = 0; i < TIMEOUTS.length; i++) {
            if (TIMEOUTS[i] > cur) { next = TIMEOUTS[i]; break; }
        }
        if (putInt("screen_off_timeout", next)) update();
    }

    // ------------------------------------------------------------------ brightness

    private View brightness() {
        final int cur = Math.max(0, Math.min(255, getInt("screen_brightness", 128)));
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(16, 12, 16, 14);
        box.setBackgroundDrawable(Ui.box(Color.WHITE, 2, 26));

        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(new IconView(act, UiArt.BRIGHT), new LinearLayout.LayoutParams(34, 34));
        TextView l = Ui.text(act, T.t("Brightness"), 19, true);
        l.setPadding(10, 0, 0, 0);
        head.addView(l, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        head.addView(Ui.text(act, (cur * 100 / 255) + "%", 19, true));
        box.addView(head);

        LinearLayout ctl = new LinearLayout(act);
        ctl.setOrientation(LinearLayout.HORIZONTAL);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = Ui.button(act, "\u2212");
        minus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { setBrightness(cur - 26); }
        });
        ctl.addView(minus, new LinearLayout.LayoutParams(74, Ui.WRAP));
        Bar bar = new Bar(act);
        bar.set(cur / 255f);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, 20, 1f);
        bp.setMargins(14, 0, 14, 0);
        ctl.addView(bar, bp);
        TextView plus = Ui.button(act, "+");
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { setBrightness(cur + 26); }
        });
        ctl.addView(plus, new LinearLayout.LayoutParams(74, Ui.WRAP));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.FILL, Ui.WRAP);
        cp.topMargin = 10;
        box.addView(ctl, cp);
        return box;
    }

    private void setBrightness(int v) {
        v = Math.max(5, Math.min(255, v));           // never 0: on some devices that switches the screen off
        if (!putInt("screen_brightness", v)) return;
        try {                                        // also apply it to this window right now
            WindowManager.LayoutParams lp = act.getWindow().getAttributes();
            lp.screenBrightness = v / 255f;
            act.getWindow().setAttributes(lp);
        } catch (Throwable t) {
            Diag.e("brightness window", t);
        }
        update();
    }

    // ------------------------------------------------------------------ saved Wi-Fi networks

    /** Choose one of the saved networks and connect, all inside the app. Reopens the panel afterwards. */
    static void networks(final Activity a, final Runnable onClose) {
        final WifiManager wm = wifi(a);
        List<WifiConfiguration> cfg = null;
        try {
            cfg = wm.isWifiEnabled() ? wm.getConfiguredNetworks() : null;
        } catch (Throwable t) {
            Diag.e("saved networks", t);
        }
        if (cfg == null) {
            Toast.makeText(a, T.t("Turn on Wi-Fi first"), Toast.LENGTH_SHORT).show();
            show(a, onClose);
            return;
        }
        final ArrayList<Integer> ids = new ArrayList<Integer>();
        final ArrayList<String> names = new ArrayList<String>();
        for (int i = 0; i < cfg.size(); i++) {
            WifiConfiguration w = cfg.get(i);
            ids.add(Integer.valueOf(w.networkId));
            String n = clean(w.SSID);
            names.add(n.length() > 0 ? n : "?");
        }
        final int saved = names.size();
        names.add(T.t("Other networks\u2026"));
        Dlg.menu(a, T.t("Networks"), names, new Dlg.Pick() {
            public void onPick(int i) {
                if (i < saved) {
                    try {
                        wm.enableNetwork(ids.get(i).intValue(), true);
                        wm.reconnect();
                        Toast.makeText(a, T.f("Connecting to {0}\u2026", names.get(i)), Toast.LENGTH_SHORT).show();
                    } catch (Throwable t) {
                        Diag.e("connect", t);
                        Toast.makeText(a, T.t("Not allowed on this device"), Toast.LENGTH_SHORT).show();
                    }
                    show(a, onClose);
                } else {
                    try {
                        a.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
                    } catch (Throwable t) {
                        Diag.e("wifi settings", t);
                        Toast.makeText(a, T.t("Cannot open this app"), Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });
    }
}

/** A small battery drawing with the charge level (and a bolt while charging). */
class BatteryGlyph extends View {
    private int pct = 100;
    private boolean charging;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    BatteryGlyph(Context c) { super(c); }

    void set(int pct, boolean charging) {
        this.pct = Math.max(0, Math.min(100, pct));
        this.charging = charging;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), sw = 2.5f;
        float tip = Math.max(3f, h / 5f), bw = w - tip;
        UiArt.roundRect(c, 0, 0, bw, h, h / 4f, Color.WHITE, Color.BLACK, sw, p);
        float pad = sw + 2f, inner = bw - 2 * pad;
        if (pct > 0) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.BLACK);
            c.drawRect(pad, pad, pad + Math.max(2f, inner * pct / 100f), h - pad, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.BLACK);
        c.drawRect(bw, h * 0.3f, w, h * 0.7f, p);
        if (charging) {
            float cx = bw / 2f, cy = h / 2f, s = h * 0.34f;
            Path bolt = new Path();
            bolt.moveTo(cx + s * 0.25f, cy - s);
            bolt.lineTo(cx - s * 0.6f, cy + s * 0.15f);
            bolt.lineTo(cx - s * 0.05f, cy + s * 0.15f);
            bolt.lineTo(cx - s * 0.25f, cy + s);
            bolt.lineTo(cx + s * 0.6f, cy - s * 0.15f);
            bolt.lineTo(cx + s * 0.05f, cy - s * 0.15f);
            bolt.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(pct >= 55 ? Color.WHITE : Color.BLACK);
            c.drawPath(bolt, p);
        }
    }
}
