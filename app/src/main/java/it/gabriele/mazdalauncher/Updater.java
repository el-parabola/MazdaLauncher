package it.gabriele.mazdalauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.os.Handler;
import android.os.Looper;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.LinearLayout;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Aggiornamento del launcher dall'ultima GitHub Release: scarica l'APK e lo passa
 * al PackageInstaller (stessa firma, quindi si installa sopra la versione attuale).
 */
public class Updater {
    static final String URL_APK =
            "https://github.com/el-parabola/MazdaLauncher/releases/latest/download/MazdaLauncher.apk";
    private static final String ACTION = "it.gabriele.mazdalauncher.INSTALL_RESULT";

    private final Activity act;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private AlertDialog dialog;
    private TextView status;
    private ProgressBar bar;
    private BroadcastReceiver receiver;

    public Updater(Activity act) { this.act = act; }

    public void start() {
        if (running) return;
        running = true;
        showDialog();
        new Thread(this::run, "updater").start();
    }

    private void showDialog() {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (24 * act.getResources().getDisplayMetrics().density);
        box.setPadding(p, p, p, p);
        status = new TextView(act);
        status.setTextSize(20);
        status.setText("Mi collego a GitHub…");
        bar = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        box.addView(status);
        box.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        dialog = new AlertDialog.Builder(act)
                .setTitle("Aggiornamento launcher")
                .setView(box)
                .setNegativeButton("Annulla", (d, w) -> running = false)
                .setOnCancelListener(d -> running = false)
                .show();
    }

    private void setStatus(final String s, final int percent) {
        ui.post(() -> {
            if (status == null) return;
            status.setText(s);
            if (percent >= 0) { bar.setIndeterminate(false); bar.setProgress(percent); }
        });
    }

    private void fail(final String msg) {
        running = false;
        ui.post(() -> {
            if (dialog != null && dialog.isShowing()) dialog.dismiss();
            unregister();
            Toast.makeText(act, msg, Toast.LENGTH_LONG).show();
        });
    }

    private void run() {
        PackageInstaller.Session session = null;
        try {
            PackageInstaller pi = act.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(act.getPackageName());
            int id = pi.createSession(params);
            session = pi.openSession(id);

            HttpURLConnection c = (HttpURLConnection) new URL(URL_APK).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setInstanceFollowRedirects(true);
            if (c.getResponseCode() != 200) {
                fail("Download non riuscito (HTTP " + c.getResponseCode() + ")");
                session.abandon();
                return;
            }
            long total = c.getContentLengthLong();
            long done = 0;
            try (InputStream in = c.getInputStream();
                 OutputStream out = session.openWrite("launcher.apk", 0, total > 0 ? total : -1)) {
                byte[] buf = new byte[32 * 1024];
                int n;
                long lastUi = 0;
                while ((n = in.read(buf)) > 0) {
                    if (!running) { session.abandon(); return; }
                    out.write(buf, 0, n);
                    done += n;
                    long now = System.currentTimeMillis();
                    if (now - lastUi > 250) {
                        lastUi = now;
                        setStatus("Scarico… " + (done / 1024 / 1024) + " MB"
                                + (total > 0 ? " / " + (total / 1024 / 1024) + " MB" : ""),
                                total > 0 ? (int) (done * 100 / total) : -1);
                    }
                }
                session.fsync(out);
            }
            setStatus("Preparo l'installazione…", 100);
            register();
            Intent i = new Intent(ACTION).setPackage(act.getPackageName());
            PendingIntent pend = PendingIntent.getBroadcast(act, id, i, PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(pend.getIntentSender());
            session.close();
            session = null;
        } catch (Exception e) {
            if (session != null) try { session.abandon(); } catch (Exception ignored) { }
            fail("Aggiornamento non riuscito: " + e.getMessage());
        }
    }

    private void register() {
        ui.post(() -> {
            if (receiver != null) return;
            receiver = new BroadcastReceiver() {
                @Override public void onReceive(Context ctx, Intent intent) {
                    int st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1);
                    if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                        // schermata di conferma del sistema (anche "consenti da questa origine")
                        Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                        if (confirm != null) {
                            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            act.startActivity(confirm);
                        }
                        if (dialog != null && dialog.isShowing()) dialog.dismiss();
                    } else if (st == PackageInstaller.STATUS_SUCCESS) {
                        running = false;
                        unregister();
                    } else {
                        String m = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                        fail("Installazione non riuscita: " + (m == null ? st : m));
                    }
                }
            };
            act.registerReceiver(receiver, new IntentFilter(ACTION));
        });
    }

    private void unregister() {
        if (receiver != null) {
            try { act.unregisterReceiver(receiver); } catch (Exception ignored) { }
            receiver = null;
        }
    }
}
