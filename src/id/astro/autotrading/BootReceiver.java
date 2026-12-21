package id.astro.autotrading;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        Store store = new Store(context);
        if (!store.serviceOn()) return;
        Intent svc = new Intent(context, TradeService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(svc);
            else context.startService(svc);
        } catch (Exception ignored) {
            // Android bisa menolak FGS dari boot di sebagian perangkat; pengguna bisa menyalakan manual.
        }
    }
}
