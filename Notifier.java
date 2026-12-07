package br.alertacripto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;

/** Cria os canais e as notificações. */
public final class Notifier {
    private Notifier() {}

    public static final String CH_ALERT = "alertas_v1";
    public static final String CH_MON = "monitor_v1";

    public static void ensureChannels(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (nm.getNotificationChannel(CH_ALERT) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CH_ALERT, "Alertas de alta", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Avisa quando a moeda bate a porcentagem de alta escolhida");
            Uri snd = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (snd == null) snd = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            ch.setSound(snd, aa);
            ch.enableVibration(true);
            ch.setVibrationPattern(new long[]{0, 600, 300, 600, 300, 900});
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }

        if (nm.getNotificationChannel(CH_MON) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CH_MON, "Monitor em segundo plano", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Notificação fixa que mantém o monitoramento ligado");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    public static Notification monitorNotification(Context c, String text) {
        return new Notification.Builder(c, CH_MON)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Alerta Cripto ativo")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(openApp(c))
                .build();
    }

    public static void updateMonitor(Context c, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(MonitorService.ID, monitorNotification(c, text));
    }

    public static void alert(Context c, Coin coin, double price, double pct, double target) {
        double value = price * coin.qty;
        double cost = coin.buy * coin.qty;
        String title = "🚀 " + coin.symbol + " bateu +" + Util.fmtTarget(target) + "%!";
        String text = "Agora " + Util.fmtPct(pct) + "  |  Preço " + Util.usd(price)
                + "\nVocê comprou a " + Util.usd(coin.buy)
                + "\nPosição: " + Util.usd(value) + " (lucro " + Util.usd(value - cost) + ")";
        int id = (int) (((coin.id * 7919L) + Math.round(target)) & 0x3fffffffL) + 1000;
        post(c, id, title, text);
    }

    public static void sendTest(Context c) {
        post(c, 999, "🚀 TESTE bateu +1000%!",
                "Se você viu e ouviu isto, os alertas estão funcionando.");
    }

    private static void post(Context c, int id, String title, String text) {
        ensureChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification n = new Notification.Builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp(c))
                .build();
        nm.notify(id, n);
    }
}
