package br.alertacripto;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Serviço que fica vigiando os preços com o app fechado e dispara os alertas. */
public class MonitorService extends Service {
    public static final int ID = 1;

    private ScheduledExecutorService exec;
    private PowerManager.WakeLock wakeLock;
    private volatile boolean stopped = false;
    private boolean started = false;

    public static void start(Context c) {
        try {
            c.startForegroundService(new Intent(c, MonitorService.class));
        } catch (Exception e) {
            // o Android pode recusar se o app estiver bloqueado em segundo plano
        }
    }

    public static void stop(Context c) {
        try {
            c.stopService(new Intent(c, MonitorService.class));
        } catch (Exception e) {
            // ignora
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Notifier.ensureChannels(this);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alertacripto:monitor");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
        }
        exec = Executors.newSingleThreadScheduledExecutor();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = Notifier.monitorNotification(this, "Iniciando...");
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(ID, n);
        }
        if (!started) {
            started = true;
            exec.execute(new Loop());
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        stopped = true;
        if (exec != null) exec.shutdownNow();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    private class Loop implements Runnable {
        @Override
        public void run() {
            try {
                tick();
            } catch (Throwable t) {
                // nunca deixa o monitor morrer por um erro isolado
            } finally {
                if (!stopped) {
                    try {
                        int s = Store.getInterval(MonitorService.this);
                        exec.schedule(this, Math.max(5, s), TimeUnit.SECONDS);
                    } catch (Throwable t) {
                        // serviço encerrando
                    }
                }
            }
        }
    }

    private void tick() {
        Context c = getApplicationContext();
        List<Coin> coins = Store.load(c);
        if (coins.isEmpty()) {
            stopped = true;
            stopSelf();
            return;
        }

        Map<String, Quote> px = Api.prices(coins);
        int ok = 0;
        for (Coin coin : coins) {
            Quote q = px.get(coin.key());
            if (q == null || !(q.price > 0) || !(coin.buy > 0)) continue;
            ok++;
            double pct = (q.price / coin.buy - 1) * 100;
            Store.setLastPrice(c, coin.id, q.price);

            List<Double> newly = new ArrayList<>();
            for (Double t : coin.targets) {
                if (pct >= t && Store.markFired(c, coin.id, t)) newly.add(t);
            }
            if (!newly.isEmpty()) {
                double max = 0;
                for (Double t : newly) if (t > max) max = t;
                Notifier.alert(c, coin, q.price, pct, max);
            }
        }

        Store.setLastCheck(c, System.currentTimeMillis());
        String hora = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String txt = ok > 0
                ? "Vigiando " + coins.size() + " moeda(s) • checado às " + hora
                : "Sem preço agora (" + Api.lastError + ") • " + hora;
        Notifier.updateMonitor(c, txt);
    }
}
