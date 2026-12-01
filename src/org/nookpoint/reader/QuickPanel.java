package org.nookpoint.reader;

import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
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
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Quick settings without leaving the app, in the spirit of the Phoenix firmware: battery level and six switches:
 * Wi-Fi, FTP server, screen rotation, screenshot, no page refresh, reboot. Drawn in the app's own style; refreshes live.
 */
class QuickPanel {
    private final Activity act;
    private final Runnable onClose;
    private LinearLayout body;
    private BroadcastReceiver rx;
    private Dialog dlg;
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

    /** The device's Wi-Fi address (for the FTP tile) or null when not connected. */
    private static String ip(Context c) {
        try {
            WifiInfo wi = wifi(c).getConnectionInfo();
            int a = wi == null ? 0 : wi.getIpAddress();
            if (a == 0) return null;
            return (a & 255) + "." + ((a >> 8) & 255) + "." + ((a >> 16) & 255) + "." + ((a >> 24) & 255);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ Wi-Fi helpers

    /**
     * Android 2.x does not always connect by itself after Wi-Fi is switched on: saved networks that failed once stay
     * disabled. So a few seconds after switching on, re-enable them and ask the system to reconnect.
     */
    private static void kick(Context c) {
        final Context app = c.getApplicationContext();
        Handler h = new Handler(Looper.getMainLooper());
        int[] delays = {4000, 10000, 20000};
        for (int i = 0; i < delays.length; i++) {
            h.postDelayed(new Runnable() {
                public void run() { ensureConnected(app); }
            }, delays[i]);
        }
    }

    private static void ensureConnected(Context app) {
        try {
            WifiManager wm = wifi(app);
            if (wm.getWifiState() != WifiManager.WIFI_STATE_ENABLED) return;
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
            if (ni != null && ni.isConnectedOrConnecting()) return;
            List<WifiConfiguration> cfg = wm.getConfiguredNetworks();
            if (cfg == null || cfg.size() == 0) return;
            for (int i = 0; i < cfg.size(); i++) {
                if (cfg.get(i).status == WifiConfiguration.Status.DISABLED) wm.enableNetwork(cfg.get(i).networkId, false);
            }
            wm.reconnect();
        } catch (Throwable t) {
            Diag.e("wifi reconnect", t);
        }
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
        sv.setLayoutParams(new LinearLayout.LayoutParams(Ui.FILL, 520));
        showing = true;
        update();
        dlg = Dlg.custom(act, T.t("Quick settings"), sv,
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
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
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
        try { act.registerReceiver(rx, f); } catch (Throwable t) { Diag.e("quick panel receiver", t); rx = null; }
    }

    private void close() {
        try { if (dlg != null) dlg.dismiss(); } catch (Throwable t) { }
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
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.FILL, Ui.WRAP);
        cl.setMargins(10, 8, 10, 4);
        body.addView(card, cl);

        // ---- the six switches
        body.addView(row(wifiTile(), ftpTile()));
        body.addView(row(tile(UiArt.ROTATE, T.t("Rotation"), Rot.label(), false, new View.OnClickListener() {
            public void onClick(View v) {
                close();                                  // the screen is about to turn and rebuild itself
                Rot.next(act);
            }
        }), tile(UiArt.SHOT, T.t("Screenshot"), T.t("Save as PNG"), false, new View.OnClickListener() {
            public void onClick(View v) { screenshot(); }
        })));
        body.addView(row(tile(UiArt.NOREFRESH, T.t("No refresh"), T.t("Tap to toggle"), false, new View.OnClickListener() {
            public void onClick(View v) { noRefresh(); }
        }), tile(UiArt.POWER, T.t("Reboot"), T.t("Needs root"), false, new View.OnClickListener() {
            public void onClick(View v) { confirmReboot(); }
        })));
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

    /** A switch: icon, name and state; black when on. */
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

    // ------------------------------------------------------------------ Wi-Fi

    private View wifiTile() {
        int st = WifiManager.WIFI_STATE_UNKNOWN;
        String detail = T.t("Not connected");
        try {
            WifiManager wm = wifi(act);
            st = wm.getWifiState();
            if (st == WifiManager.WIFI_STATE_ENABLED) {
                ConnectivityManager cm = (ConnectivityManager) act.getSystemService(Context.CONNECTIVITY_SERVICE);
                NetworkInfo ni = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
                NetworkInfo.DetailedState ds = ni == null ? null : ni.getDetailedState();
                if (ni != null && ni.isConnected()) {
                    WifiInfo wi = wm.getConnectionInfo();
                    String ssid = wi == null ? "" : clean(wi.getSSID());
                    detail = ssid.length() > 0 ? ssid : T.t("On");
                } else if (ds == NetworkInfo.DetailedState.CONNECTING) {
                    detail = T.t("Connecting\u2026");
                } else if (ds == NetworkInfo.DetailedState.AUTHENTICATING) {
                    detail = T.t("Authenticating\u2026");
                } else if (ds == NetworkInfo.DetailedState.OBTAINING_IPADDR) {
                    detail = T.t("Getting address\u2026");
                } else if (ds == NetworkInfo.DetailedState.SCANNING) {
                    detail = T.t("Scanning\u2026");
                }
            }
        } catch (Throwable t) {
            Diag.e("wifi state", t);
        }
        boolean on = st == WifiManager.WIFI_STATE_ENABLED || st == WifiManager.WIFI_STATE_ENABLING;
        String text;
        if (st == WifiManager.WIFI_STATE_ENABLING) text = T.t("Turning on\u2026");
        else if (st == WifiManager.WIFI_STATE_DISABLING) text = T.t("Turning off\u2026");
        else if (st == WifiManager.WIFI_STATE_ENABLED) text = detail;
        else text = T.t("Off");
        return tile(UiArt.WIFI, "Wi-Fi", text, on, new View.OnClickListener() {
            public void onClick(View v) { toggleWifi(); }
        });
    }

    private void toggleWifi() {
        try {
            WifiManager wm = wifi(act);
            boolean turnOn = !wifiOn(act);
            if (!turnOn && FtpService.isRunning()) FtpService.stopIt(act);
            boolean ok = wm.setWifiEnabled(turnOn);
            if (!ok) Toast.makeText(act, T.t("Could not connect"), Toast.LENGTH_SHORT).show();
            if (turnOn) kick(act);
        } catch (Throwable t) {
            Diag.e("wifi toggle", t);
            Toast.makeText(act, T.t("Not allowed on this device"), Toast.LENGTH_SHORT).show();
        }
        update();
    }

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
                        boolean ok = wm.enableNetwork(ids.get(i).intValue(), true);     // the same call the system Wi-Fi screen makes
                        wm.saveConfiguration();
                        Toast.makeText(a, ok ? T.f("Connecting to {0}\u2026", names.get(i)) : T.t("Could not connect"),
                                Toast.LENGTH_SHORT).show();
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

    // ------------------------------------------------------------------ FTP

    private View ftpTile() {
        boolean on = FtpService.isRunning();
        String ip = on ? ip(act) : null;
        String text = on ? (ip != null ? "ftp://" + ip + ":" + FtpService.PORT : T.t("On")) : T.t("Off");
        return tile(UiArt.FTP, "FTP", text, on, new View.OnClickListener() {
            public void onClick(View v) {
                if (FtpService.isRunning()) {
                    FtpService.stopIt(act);
                } else if (ip(act) == null) {
                    Toast.makeText(act, T.t("Connect to Wi-Fi first"), Toast.LENGTH_SHORT).show();
                } else {
                    FtpService.start(act);
                }
                update();
            }
        });
    }

    // ------------------------------------------------------------------ screenshot, refresh, reboot

    /** Closes the panel, then takes a screenshot of the whole screen the way Phoenix does (fb2png, as root). */
    private void screenshot() {
        final Activity a = act;
        close();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            public void run() { shoot(a); }
        }, 500);
    }

    private static void shoot(final Activity a) {
        final Handler ui = new Handler(Looper.getMainLooper());
        File dir = new File(Environment.getExternalStorageDirectory(), "Pictures/Screenshots");
        dir.mkdirs();
        final File f = new File(dir, "NookPoint-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".png");
        new Thread(new Runnable() {
            public void run() {
                boolean ok = false;
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "/data/local/fb2png " + f.getAbsolutePath()});
                    try { p.getOutputStream().close(); } catch (IOException e) { }
                    p.waitFor();
                    ok = f.length() > 0;
                } catch (Throwable t) {
                    Diag.e("fb2png", t);
                }
                final boolean done = ok;
                ui.post(new Runnable() {
                    public void run() {
                        if (!done) shootInApp(a, f);              // no root or no fb2png: at least capture our own screen
                        else Toast.makeText(a, T.f("Saved: {0}", f.getAbsolutePath()), Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private static void shootInApp(Activity a, File f) {
        FileOutputStream fo = null;
        try {
            View v = a.getWindow().getDecorView();
            int w = v.getWidth(), h = v.getHeight();
            if (w <= 0 || h <= 0) throw new IllegalStateException("the screen is empty");
            Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            c.drawColor(Color.WHITE);
            v.draw(c);
            fo = new FileOutputStream(f);
            bm.compress(Bitmap.CompressFormat.PNG, 100, fo);
            fo.flush();
            bm.recycle();
            Toast.makeText(a, T.f("Saved: {0}", f.getAbsolutePath()), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Diag.e("screenshot", t);
            Toast.makeText(a, T.t("Screenshot failed"), Toast.LENGTH_LONG).show();
        } finally {
            try { if (fo != null) fo.close(); } catch (IOException e) { }
        }
    }

    /**
     * "No refresh" is the e-ink A2 mode of the Phoenix kernel: the screen stops redrawing itself, so there is no flash
     * at all. Phoenix switches it with the NoRefresh app; starting that app again toggles the mode, so do the same.
     */
    private void noRefresh() {
        close();
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.setClassName("com.eink.norefresh", "com.eink.norefresh.A2Activity");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
            return;
        } catch (Throwable t) {
            Diag.e("norefresh direct", t);
        }
        try {                                                  // another build of the app: find it by its package name
            PackageManager pm = act.getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
            for (int k = 0; k < apps.size(); k++) {
                String pkg = apps.get(k).activityInfo.packageName, cls = apps.get(k).activityInfo.name;
                if (pkg.toLowerCase(Locale.US).contains("norefresh") && !cls.toLowerCase(Locale.US).contains("pref")) {
                    Intent i = new Intent(Intent.ACTION_MAIN);
                    i.setClassName(pkg, cls);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    act.startActivity(i);
                    return;
                }
            }
        } catch (Throwable t) {
            Diag.e("norefresh search", t);
        }
        Toast.makeText(act, T.t("NoRefresh app not found"), Toast.LENGTH_LONG).show();
    }

    private void confirmReboot() {
        close();
        Dlg.message(act, T.t("Reboot"), T.t("Reboot the device now?"), T.t("Reboot"), new Runnable() {
            public void run() { reboot(act); }
        }, T.t("Cancel"), null);
    }

    private static void reboot(Activity a) {
        Toast.makeText(a, T.t("Rebooting\u2026"), Toast.LENGTH_LONG).show();
        String[][] tries = {{"su", "-c", "reboot"}, {"reboot"}, {"su", "-c", "/system/bin/reboot"}};
        for (int i = 0; i < tries.length; i++) {
            try {
                Runtime.getRuntime().exec(tries[i]);
                return;
            } catch (Throwable t) {
                Diag.e("reboot " + tries[i][0], t);
            }
        }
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
