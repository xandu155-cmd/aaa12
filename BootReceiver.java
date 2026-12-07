package br.alertacripto;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Religa o monitor quando o celular reinicia ou o app é atualizado. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (!Store.load(context).isEmpty()) {
                MonitorService.start(context);
            }
        } catch (Exception e) {
            // ignora
        }
    }
}
