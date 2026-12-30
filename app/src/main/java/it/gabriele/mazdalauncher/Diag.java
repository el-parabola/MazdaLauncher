package it.gabriele.mazdalauncher;

import android.Manifest;
import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * Diagnostica senza ADB: registro eventi su file, gestore dei crash, report dell'unità
 * e piccolo server web (porta 8080) per leggere il report dal telefono sullo stesso hotspot.
 */
final class Diag {
    private static final String LOG = "launcher.log";
    private static final String CRASH = "crash.log";
    private static final long MAX_LOG = 96 * 1024;
    static final int PORT = 8080;

    private static File dir;
    private static final Object lock = new Object();

    private Diag() {}

    /** Da chiamare una volta all'avvio: installa il gestore dei crash. */
    static void init(Context c) {
        dir = c.getApplicationContext().getFilesDir();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                write(CRASH, stamp() + " thread=" + t.getName() + "\n" + sw + "\n", true);
                log("CRASH", e.getClass().getSimpleName() + ": " + e.getMessage());
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    static void log(String tag, String msg) {
        try {
            write(LOG, stamp() + " [" + tag + "] " + msg + "\n", true);
        } catch (Throwable ignored) { }
    }

    static void log(String tag, Throwable e) {
        log(tag, e.getClass().getSimpleName() + ": " + e.getMessage());
    }

    private static String stamp() {
        return new SimpleDateFormat("dd/MM HH:mm:ss", Locale.ITALY).format(new Date());
    }

    private static void write(String name, String text, boolean append) throws IOException {
        if (dir == null) return;
        synchronized (lock) {
            File f = new File(dir, name);
            if (f.length() > MAX_LOG) { // tiene solo la metà più recente
                String tail = tail(f, (int) (MAX_LOG / 2));
                try (FileWriter w = new FileWriter(f, false)) { w.write(tail); }
            }
            try (FileWriter w = new FileWriter(f, append)) { w.write(text); }
        }
    }

    private static String tail(File f, int bytes) {
        if (f == null || !f.exists()) return "";
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long len = r.length();
            long from = Math.max(0, len - bytes);
            r.seek(from);
            byte[] b = new byte[(int) (len - from)];
            r.readFully(b);
            String s = new String(b, StandardCharsets.UTF_8);
            if (from > 0) { int nl = s.indexOf('\n'); if (nl >= 0) s = s.substring(nl + 1); }
            return s;
        } catch (Exception e) {
            return "";
        }
    }

    static void clear() {
        synchronized (lock) {
            if (dir == null) return;
            new File(dir, LOG).delete();
            new File(dir, CRASH).delete();
        }
    }

    /** Testo completo del report. */
    static String report(Context c) {
        StringBuilder s = new StringBuilder(8192);
        s.append("=== MAZDA LAUNCHER – DIAGNOSTICA ===\n");
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            s.append("Launcher: ").append(pi.versionName).append(" (").append(pi.versionCode).append(")\n");
        } catch (Exception ignored) { }
        s.append("Ora: ").append(stamp()).append("\n\n");

        s.append("--- Sistema ---\n");
        s.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        s.append("Produttore/modello: ").append(Build.MANUFACTURER).append(" / ").append(Build.MODEL).append("\n");
        s.append("Device/board/hardware: ").append(Build.DEVICE).append(" / ").append(Build.BOARD)
                .append(" / ").append(Build.HARDWARE).append("\n");
        s.append("Build: ").append(Build.DISPLAY).append("\n");
        s.append("Fingerprint: ").append(Build.FINGERPRINT).append("\n");
        s.append("ABI: ").append(android.text.TextUtils.join(",", Build.SUPPORTED_ABIS)).append("\n");
        s.append("Patch sicurezza: ").append(Build.VERSION.SECURITY_PATCH).append("\n");

        s.append("\n--- Schermo ---\n");
        try {
            WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics real = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(real);
            DisplayMetrics m = c.getResources().getDisplayMetrics();
            s.append("Reale: ").append(real.widthPixels).append("x").append(real.heightPixels)
                    .append(" px, ").append(real.densityDpi).append(" dpi\n");
            s.append("Area app: ").append(m.widthPixels).append("x").append(m.heightPixels)
                    .append(" px = ").append(Math.round(m.widthPixels / m.density)).append("x")
                    .append(Math.round(m.heightPixels / m.density)).append(" dp (densità ")
                    .append(m.density).append(", font ").append(m.scaledDensity).append(")\n");
            s.append("Frequenza: ").append(wm.getDefaultDisplay().getRefreshRate()).append(" Hz\n");
        } catch (Exception e) { s.append("errore: ").append(e).append("\n"); }

        s.append("\n--- Memoria ---\n");
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            s.append("RAM: ").append(mi.availMem >> 20).append(" MB liberi su ").append(mi.totalMem >> 20)
                    .append(" MB").append(mi.lowMemory ? " (POCA MEMORIA)" : "").append("\n");
            s.append("Limite heap app: ").append(am.getMemoryClass()).append(" MB\n");
            StatFs st = new StatFs(Environment.getDataDirectory().getPath());
            s.append("Spazio dati: ").append(st.getAvailableBytes() >> 20).append(" MB liberi su ")
                    .append(st.getTotalBytes() >> 20).append(" MB\n");
        } catch (Exception e) { s.append("errore: ").append(e).append("\n"); }

        s.append("\n--- Rete ---\n");
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            s.append("Rete attiva: ").append(ni == null ? "nessuna" : ni.getTypeName() + " " + ni.getState()).append("\n");
            WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            s.append("Wi-Fi acceso: ").append(w.isWifiEnabled()).append("\n");
            WifiInfo wi = w.getConnectionInfo();
            if (wi != null) {
                s.append("SSID: ").append(wi.getSSID()).append(", segnale ").append(wi.getRssi())
                        .append(" dBm, ").append(wi.getLinkSpeed()).append(" Mbps\n");
            }
            if (c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                int n = w.getConfiguredNetworks() == null ? 0 : w.getConfiguredNetworks().size();
                s.append("Reti salvate: ").append(n).append("\n");
            }
            s.append("IP: ").append(localIps()).append("\n");
        } catch (Exception e) { s.append("errore: ").append(e).append("\n"); }

        s.append("\n--- Permessi e GPS ---\n");
        String[] perms = {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_SETTINGS};
        for (String p : perms) {
            boolean ok = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
            s.append(p.substring(p.lastIndexOf('.') + 1)).append(": ").append(ok ? "sì" : "no").append("\n");
        }
        try {
            LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            s.append("Provider GPS: ").append(lm.isProviderEnabled(LocationManager.GPS_PROVIDER)).append(", rete: ")
                    .append(lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)).append("\n");
            s.append("Tutti i provider: ").append(lm.getAllProviders()).append("\n");
        } catch (Exception e) { s.append("errore: ").append(e).append("\n"); }
        String ln = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        s.append("Accesso notifiche (musica): ")
                .append(ln != null && ln.contains(c.getPackageName()) ? "concesso" : "NON concesso").append("\n");

        s.append("\n--- Pacchetti del produttore (com.syu / microntek / ts / nwd / hct / mtk) ---\n");
        List<String> all = new ArrayList<>();
        List<String> vendor = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            boolean launch = pm.getLaunchIntentForPackage(ai.packageName) != null;
            String line = ai.packageName + (sys ? " [sistema]" : "") + (launch ? " [avviabile]" : "");
            all.add(line);
            String p = ai.packageName;
            if (p.startsWith("com.syu") || p.startsWith("com.microntek") || p.startsWith("com.ts")
                    || p.startsWith("com.nwd") || p.startsWith("com.hct") || p.contains("mediatek")
                    || p.contains("carsettings") || p.contains("radio") || p.contains("bluetooth")
                    || p.contains("btphone") || p.contains("dvr") || p.contains("canbus")) {
                vendor.add(line + "  (" + label(pm, ai) + ")");
            }
        }
        Collections.sort(vendor);
        for (String v : vendor) s.append(v).append("\n");

        s.append("\n--- App avviabili ---\n");
        List<String> launchable = new ArrayList<>();
        for (String a : all) if (a.contains("[avviabile]")) launchable.add(a);
        Collections.sort(launchable);
        for (String a : launchable) s.append(a).append("\n");

        File crash = dir == null ? null : new File(dir, CRASH);
        s.append("\n--- Ultimo crash ---\n");
        String cr = tail(crash, 6000);
        s.append(cr.isEmpty() ? "nessuno\n" : cr);

        File lg = dir == null ? null : new File(dir, LOG);
        s.append("\n--- Registro eventi (ultime righe) ---\n");
        String lt = tail(lg, 20000);
        s.append(lt.isEmpty() ? "vuoto\n" : lt);
        return s.toString();
    }

    private static String label(PackageManager pm, ApplicationInfo ai) {
        try { return String.valueOf(pm.getApplicationLabel(ai)); } catch (Exception e) { return "?"; }
    }

    /** Indirizzi IPv4 locali, per aprire il report dal telefono. */
    static String localIps() {
        StringBuilder b = new StringBuilder();
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a instanceof Inet4Address) {
                        if (b.length() > 0) b.append(", ");
                        b.append(a.getHostAddress()).append(" (").append(ni.getName()).append(")");
                    }
                }
            }
        } catch (Exception ignored) { }
        return b.length() == 0 ? "nessuno" : b.toString();
    }

    // ---------- Server web per leggere il report dal telefono ----------
    static final class Server {
        private final Context ctx;
        private volatile ServerSocket ss;
        private volatile boolean run;

        Server(Context c) { ctx = c.getApplicationContext(); }

        boolean start() {
            try {
                ss = new ServerSocket(PORT);
            } catch (IOException e) {
                log("DIAG", "server non avviato: " + e.getMessage());
                return false;
            }
            run = true;
            Thread t = new Thread(() -> {
                while (run) {
                    try (Socket s = ss.accept()) {
                        s.setSoTimeout(3000);
                        BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream()));
                        String line;
                        while ((line = r.readLine()) != null && !line.isEmpty()) { /* scarta gli header */ }
                        byte[] body = ("<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'>"
                                + "<title>Mazda Launcher</title><pre style='white-space:pre-wrap;font:13px monospace'>"
                                + escape(report(ctx)) + "</pre>").getBytes(StandardCharsets.UTF_8);
                        OutputStream o = s.getOutputStream();
                        o.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                                + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                        o.write(body);
                        o.flush();
                    } catch (Exception e) {
                        if (!run) break;
                    }
                }
            }, "diag-server");
            t.setDaemon(true);
            t.start();
            return true;
        }

        void stop() {
            run = false;
            try { if (ss != null) ss.close(); } catch (IOException ignored) { }
        }

        private static String escape(String x) {
            return x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }
}
