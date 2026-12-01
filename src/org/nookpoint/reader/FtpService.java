package org.nookpoint.reader;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.Environment;
import android.os.IBinder;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * A small FTP server for the memory card (port 2121, no password). Start and stop it from the quick settings panel.
 * Supports what common clients need: listing, download, upload, resume-less transfers, rename, delete, folders.
 */
public class FtpService extends Service {
    static final int PORT = 2121;
    private static volatile boolean running;

    private ServerSocket server;
    private volatile boolean stop;
    private WifiManager.WifiLock lock;
    private final ArrayList<Socket> socks = new ArrayList<Socket>();

    static boolean isRunning() { return running; }

    static void start(Context c) {
        running = true;
        c.startService(new Intent(c, FtpService.class));
    }

    static void stopIt(Context c) {
        running = false;
        c.stopService(new Intent(c, FtpService.class));
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        if (server == null) startServer();
        return START_NOT_STICKY;
    }

    private void startServer() {
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(PORT));
        } catch (Throwable t) {
            Diag.e("ftp start", t);
            server = null;
            running = false;
            stopSelf();
            return;
        }
        running = true;
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            lock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL, "nookpoint-ftp");
            lock.acquire();
        } catch (Throwable t) {
            Diag.e("ftp wifi lock", t);
        }
        final File root = Environment.getExternalStorageDirectory();
        new Thread(new Runnable() {
            public void run() {
                while (!stop) {
                    try {
                        Socket s = server.accept();
                        synchronized (socks) { socks.add(s); }
                        new Thread(new Session(s, root, socks), "ftp-session").start();
                    } catch (Throwable t) {
                        if (!stop) Diag.e("ftp accept", t);
                        break;
                    }
                }
            }
        }, "ftp-accept").start();
    }

    @Override
    public void onDestroy() {
        stop = true;
        running = false;
        try { if (server != null) server.close(); } catch (Throwable t) { }
        synchronized (socks) {
            for (int i = 0; i < socks.size(); i++) {
                try { socks.get(i).close(); } catch (Throwable t) { }
            }
            socks.clear();
        }
        try { if (lock != null && lock.isHeld()) lock.release(); } catch (Throwable t) { }
        super.onDestroy();
    }

    /** One client connection. */
    private static class Session implements Runnable {
        private final Socket ctl;
        private final File root;
        private final ArrayList<Socket> socks;
        private OutputStream out;
        private String cwd = "/";
        private String virt = "/";
        private ServerSocket pasv;
        private String actHost;
        private int actPort;
        private File renameFrom;
        private final SimpleDateFormat df = new SimpleDateFormat("MMM dd HH:mm", Locale.US);

        Session(Socket s, File root, ArrayList<Socket> socks) {
            this.ctl = s;
            this.root = root;
            this.socks = socks;
        }

        public void run() {
            try {
                ctl.setSoTimeout(600000);
                BufferedReader in = new BufferedReader(new InputStreamReader(ctl.getInputStream(), "UTF-8"));
                out = ctl.getOutputStream();
                reply("220 NookPoint FTP ready");
                String line;
                while ((line = in.readLine()) != null) {
                    String cmd = line, arg = "";
                    int sp = line.indexOf(' ');
                    if (sp > 0) {
                        cmd = line.substring(0, sp);
                        arg = line.substring(sp + 1).trim();
                    }
                    if (!handle(cmd.toUpperCase(Locale.US), arg)) break;
                }
            } catch (Throwable t) {
                // the client went away
            } finally {
                closePasv();
                try { ctl.close(); } catch (IOException e) { }
                synchronized (socks) { socks.remove(ctl); }
            }
        }

        private void reply(String s) throws IOException {
            raw(s + "\r\n");
        }

        private void raw(String s) throws IOException {
            out.write(s.getBytes("UTF-8"));
            out.flush();
        }

        private void closePasv() {
            if (pasv != null) {
                try { pasv.close(); } catch (IOException e) { }
                pasv = null;
            }
        }

        /** Turns a client path into a file under the root; ".." can never leave it. Sets {@link #virt}. */
        private File resolve(String arg) {
            String full = arg.startsWith("/") ? arg : (cwd.equals("/") ? "/" + arg : cwd + "/" + arg);
            ArrayList<String> parts = new ArrayList<String>();
            String[] sp = full.split("/");
            for (int i = 0; i < sp.length; i++) {
                String x = sp[i];
                if (x.length() == 0 || x.equals(".")) continue;
                if (x.equals("..")) {
                    if (parts.size() > 0) parts.remove(parts.size() - 1);
                } else {
                    parts.add(x);
                }
            }
            StringBuilder v = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) v.append('/').append(parts.get(i));
            virt = v.length() == 0 ? "/" : v.toString();
            return v.length() == 0 ? root : new File(root, v.toString());
        }

        private Socket openData() {
            try {
                if (pasv != null) {
                    pasv.setSoTimeout(20000);
                    Socket d = pasv.accept();
                    closePasv();
                    return d;
                }
                if (actHost != null) {
                    Socket d = new Socket(actHost, actPort);
                    actHost = null;
                    return d;
                }
            } catch (Throwable t) {
                closePasv();
            }
            return null;
        }

        private String line(File x) {
            return (x.isDirectory() ? "drwxr-xr-x" : "-rw-r--r--") + " 1 ftp ftp " + (x.isDirectory() ? 4096L : x.length())
                    + " " + df.format(new Date(x.lastModified())) + " " + x.getName();
        }

        /** Returns false when the session should end. */
        private boolean handle(String cmd, String arg) throws IOException {
            if (cmd.equals("USER")) {
                reply("331 Send any password");
            } else if (cmd.equals("PASS")) {
                reply("230 Logged in");
            } else if (cmd.equals("SYST")) {
                reply("215 UNIX Type: L8");
            } else if (cmd.equals("FEAT")) {
                raw("211-Features:\r\n UTF8\r\n SIZE\r\n MDTM\r\n211 End\r\n");
            } else if (cmd.equals("OPTS") || cmd.equals("TYPE") || cmd.equals("MODE") || cmd.equals("STRU") || cmd.equals("NOOP")) {
                reply("200 OK");
            } else if (cmd.equals("PWD") || cmd.equals("XPWD")) {
                reply("257 \"" + cwd + "\" is the current directory");
            } else if (cmd.equals("CWD") || cmd.equals("XCWD")) {
                File f = resolve(arg);
                if (f.isDirectory()) {
                    cwd = virt;
                    reply("250 OK");
                } else {
                    reply("550 No such directory");
                }
            } else if (cmd.equals("CDUP") || cmd.equals("XCUP")) {
                resolve("..");
                cwd = virt;
                reply("250 OK");
            } else if (cmd.equals("PASV")) {
                closePasv();
                pasv = new ServerSocket(0, 1, ctl.getLocalAddress());
                byte[] a = ctl.getLocalAddress().getAddress();
                int p = pasv.getLocalPort();
                if (a.length != 4) {
                    closePasv();
                    reply("425 Cannot open passive connection");
                } else {
                    reply("227 Entering Passive Mode (" + (a[0] & 255) + "," + (a[1] & 255) + "," + (a[2] & 255) + ","
                            + (a[3] & 255) + "," + (p >> 8) + "," + (p & 255) + ")");
                }
            } else if (cmd.equals("EPSV")) {
                closePasv();
                pasv = new ServerSocket(0, 1, ctl.getLocalAddress());
                reply("229 Entering Extended Passive Mode (|||" + pasv.getLocalPort() + "|)");
            } else if (cmd.equals("PORT")) {
                String[] p = arg.split(",");
                if (p.length == 6) {
                    closePasv();
                    actHost = p[0].trim() + "." + p[1].trim() + "." + p[2].trim() + "." + p[3].trim();
                    actPort = Integer.parseInt(p[4].trim()) * 256 + Integer.parseInt(p[5].trim());
                    reply("200 OK");
                } else {
                    reply("501 Bad PORT");
                }
            } else if (cmd.equals("LIST") || cmd.equals("NLST")) {
                String a = arg;
                while (a.startsWith("-")) {                         // options such as -a or -l are ignored
                    int sp = a.indexOf(' ');
                    a = sp < 0 ? "" : a.substring(sp + 1).trim();
                }
                File f = resolve(a.length() == 0 ? "." : a);
                if (!f.exists()) {
                    reply("550 Not found");
                    return true;
                }
                File[] items = f.isDirectory() ? f.listFiles() : new File[]{f};
                if (items == null) items = new File[0];
                Arrays.sort(items);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < items.length; i++) {
                    sb.append(cmd.equals("NLST") ? items[i].getName() : line(items[i])).append("\r\n");
                }
                reply("150 Here comes the listing");
                Socket d = openData();
                if (d == null) {
                    reply("425 Cannot open data connection");
                    return true;
                }
                try {
                    OutputStream o = d.getOutputStream();
                    o.write(sb.toString().getBytes("UTF-8"));
                    o.flush();
                    reply("226 Done");
                } catch (IOException e) {
                    reply("426 Transfer aborted");
                } finally {
                    try { d.close(); } catch (IOException e) { }
                }
            } else if (cmd.equals("RETR")) {
                File f = resolve(arg);
                if (!f.isFile()) {
                    reply("550 No such file");
                    return true;
                }
                reply("150 Sending the file");
                Socket d = openData();
                if (d == null) {
                    reply("425 Cannot open data connection");
                    return true;
                }
                InputStream is = null;
                try {
                    is = new FileInputStream(f);
                    OutputStream o = d.getOutputStream();
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) > 0) o.write(buf, 0, n);
                    o.flush();
                    reply("226 Done");
                } catch (IOException e) {
                    reply("426 Transfer aborted");
                } finally {
                    try { if (is != null) is.close(); } catch (IOException e) { }
                    try { d.close(); } catch (IOException e) { }
                }
            } else if (cmd.equals("STOR") || cmd.equals("APPE")) {
                File f = resolve(arg);
                File dir = f.getParentFile();
                if (arg.length() == 0 || f.equals(root) || dir == null || !dir.isDirectory()) {
                    reply("553 Cannot write there");
                    return true;
                }
                reply("150 Ready to receive");
                Socket d = openData();
                if (d == null) {
                    reply("425 Cannot open data connection");
                    return true;
                }
                FileOutputStream fo = null;
                try {
                    fo = new FileOutputStream(f, cmd.equals("APPE"));
                    InputStream is = d.getInputStream();
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) > 0) fo.write(buf, 0, n);
                    fo.flush();
                    reply("226 Done");
                } catch (IOException e) {
                    reply("451 Write failed");
                } finally {
                    try { if (fo != null) fo.close(); } catch (IOException e) { }
                    try { d.close(); } catch (IOException e) { }
                }
            } else if (cmd.equals("DELE")) {
                File f = resolve(arg);
                reply(f.isFile() && f.delete() ? "250 Deleted" : "550 Cannot delete");
            } else if (cmd.equals("RMD") || cmd.equals("XRMD")) {
                File f = resolve(arg);
                reply(!f.equals(root) && f.isDirectory() && f.delete() ? "250 Removed" : "550 Cannot remove (is it empty?)");
            } else if (cmd.equals("MKD") || cmd.equals("XMKD")) {
                File f = resolve(arg);
                reply(f.mkdirs() ? "257 \"" + virt + "\" created" : "550 Cannot create");
            } else if (cmd.equals("RNFR")) {
                File f = resolve(arg);
                if (f.exists() && !f.equals(root)) {
                    renameFrom = f;
                    reply("350 Ready for the new name");
                } else {
                    renameFrom = null;
                    reply("550 Not found");
                }
            } else if (cmd.equals("RNTO")) {
                File to = resolve(arg);
                boolean ok = renameFrom != null && !to.exists() && renameFrom.renameTo(to);
                renameFrom = null;
                reply(ok ? "250 Renamed" : "550 Cannot rename");
            } else if (cmd.equals("SIZE")) {
                File f = resolve(arg);
                if (f.isFile()) reply("213 " + f.length()); else reply("550 No such file");
            } else if (cmd.equals("MDTM")) {
                File f = resolve(arg);
                if (f.exists()) {
                    SimpleDateFormat g = new SimpleDateFormat("yyyyMMddHHmmss", Locale.US);
                    g.setTimeZone(TimeZone.getTimeZone("GMT"));
                    reply("213 " + g.format(new Date(f.lastModified())));
                } else {
                    reply("550 No such file");
                }
            } else if (cmd.equals("ABOR")) {
                reply("226 OK");
            } else if (cmd.equals("QUIT")) {
                reply("221 Goodbye");
                return false;
            } else {
                reply("502 Command not implemented");
            }
            return true;
        }
    }
}
