package id.astro.autotrading;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.util.List;
import java.util.Locale;

/** Foreground service: scan berkala + auto paper long/short searah tren. Android bisa membatasi di latar; notifikasi selalu tampil. */
public class TradeService extends Service {
    public static final String CHANNEL = "autotrading";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean running = false;
    private final Runnable loop = new Runnable() {
        @Override public void run() {
            if (!running) return;
            new Thread(() -> {
                String summary;
                try {
                    StringBuilder err = new StringBuilder();
                    List<Engine.Signal> signals = Engine.scanAll(getApplicationContext(), err);
                    summary = Engine.runAuto(getApplicationContext(), signals);
                    if (!signals.isEmpty()) {
                        Engine.Signal top = signals.get(0);
                        summary += " | Teratas: " + top.symbol + " arah " + top.direction + " skor " + String.format(Locale.US, "%.0f", top.score)
                            + " (" + top.gatesPassed + "/9 syarat).";
                    }
                } catch (Exception e) {
                    summary = "Scan gagal: " + e.getMessage();
                }
                new Store(getApplicationContext()).p.edit()
                    .putString("lastScan", summary)
                    .putLong("lastScanAt", System.currentTimeMillis()).apply();
                notifyStatus(summary);
            }).start();
            int interval = Math.max(15, new Store(getApplicationContext()).intervalMin());
            handler.postDelayed(this, interval * 60L * 1000L);
        }
    };

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        createChannel();
        startForeground(1, buildNotification("Mesin paper trading jalan. Scan berkala aktif."));
        new Store(this).p.edit().putBoolean("serviceOn", true).apply();
        if (!running) { running = true; handler.post(loop); }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacks(loop);
        new Store(this).p.edit().putBoolean("serviceOn", false).apply();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Auto Trading Paper", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Status scan dan auto paper long/short");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }
    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, TradeService.class).setAction("STOP");
        // Tombol stop membuka aplikasi; penghentian pasti dari tombol di aplikasi / geser notifikasi tidak cukup untuk FGS.
        PendingIntent stopPi = PendingIntent.getActivity(this, 1, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("Auto Trading Crypto+Gold (PAPER)")
            .setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentIntent(pi)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Buka & Stop", stopPi)
            .build();
    }
    private void notifyStatus(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(1, buildNotification(text));
    }
}
