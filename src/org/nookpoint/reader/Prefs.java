package org.nookpoint.reader;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import java.io.File;
import java.util.ArrayList;

class Prefs {
    private static SharedPreferences sp;
    private static Context app;

    static void init(Context c) {
        if (sp == null) {
            app = c.getApplicationContext();
            sp = app.getSharedPreferences("nookpoint", 0);
            T.reload();
            Diag.install(app);
        }
        if (c instanceof android.app.Activity) Rot.apply((android.app.Activity) c);
    }
    static android.content.res.AssetManager assets() { return app.getAssets(); }
    static String get(String k, String d) { return sp.getString(k, d); }
    static void put(String k, String v) { sp.edit().putString(k, v).commit(); }
    static int getInt(String k, int d) { return sp.getInt(k, d); }

    static File root() { return Environment.getExternalStorageDirectory(); }
    static File booksDir() {
        File d = new File(root(), "Books");
        if (!d.exists()) d.mkdirs();
        return d;
    }
    static File fontsDir() { return new File(root(), "fonts"); }
    static File dictDir() { return new File(root(), "dictionaries"); }

    static int[] getPos(String path) {
        String s = get("pos:" + path, null);
        if (s != null) {
            try {
                int i = s.indexOf(':');
                return new int[]{Integer.parseInt(s.substring(0, i)), Integer.parseInt(s.substring(i + 1))};
            } catch (Exception e) { }
        }
        return new int[]{0, 0};
    }

    static void savePos(String path, int ch, int off, int pct) {
        sp.edit().putString("pos:" + path, ch + ":" + off).putInt("pct:" + path, pct)
                .putString("last", path).commit();
    }

    static ArrayList<String> recents() {
        ArrayList<String> r = new ArrayList<String>();
        String s = get("recent", "");
        if (s.length() > 0) {
            String[] parts = s.split("\n");
            for (int i = 0; i < parts.length; i++) if (parts[i].length() > 0) r.add(parts[i]);
        }
        return r;
    }

    /** Replaces everything with the given {type, key, value} items (used by backup restore). */
    static void restoreAll(ArrayList<String[]> items) {
        SharedPreferences.Editor e = sp.edit();
        e.clear();
        for (int i = 0; i < items.size(); i++) {
            String[] it = items.get(i);
            try {
                if (it[0].equals("i")) e.putInt(it[1], Integer.parseInt(it[2]));
                else if (it[0].equals("l")) e.putLong(it[1], Long.parseLong(it[2]));
                else if (it[0].equals("b")) e.putBoolean(it[1], Boolean.parseBoolean(it[2]));
                else if (it[0].equals("f")) e.putFloat(it[1], Float.parseFloat(it[2]));
                else e.putString(it[1], it[2]);
            } catch (Exception x) {
                // skip a damaged entry
            }
        }
        e.commit();
    }

    static void putMany(String[] kv) {
        SharedPreferences.Editor e = sp.edit();
        for (int i = 0; i + 1 < kv.length; i += 2) e.putString(kv[i], kv[i + 1]);
        e.commit();
    }

    static java.util.Map<String, ?> all() { return sp.getAll(); }

    static String author(String path) { return get("author:" + path, ""); }

    static void remove(String... keys) {
        SharedPreferences.Editor e = sp.edit();
        for (int i = 0; i < keys.length; i++) e.remove(keys[i]);
        e.commit();
    }

    static void setPct(String path, int v) { sp.edit().putInt("pct:" + path, v).commit(); }

    static void removeRecent(String path) {
        ArrayList<String> r = recents();
        r.remove(path);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < r.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(r.get(i));
        }
        sp.edit().putString("recent", sb.toString()).commit();
    }

    static void addRecent(String path, String title, String author) {
        ArrayList<String> r = recents();
        r.remove(path);
        r.add(0, path);
        while (r.size() > 8) r.remove(r.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < r.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(r.get(i));
        }
        sp.edit().putString("recent", sb.toString()).putString("title:" + path, title)
                .putString("author:" + path, author == null ? "" : author)
                .putString("opened:" + path, String.valueOf(System.currentTimeMillis()))
                .putString("last", path).commit();
    }

    static String title(String path) {
        String t = get("title:" + path, null);
        if (t != null) return t;
        String n = new File(path).getName();
        int d = n.lastIndexOf('.');
        return d > 0 ? n.substring(0, d) : n;
    }
    static int pct(String path) { return getInt("pct:" + path, 0); }
}
