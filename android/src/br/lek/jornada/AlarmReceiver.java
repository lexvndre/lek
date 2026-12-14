package br.lek.jornada;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Dispara os avisos agendados e trata o botão "Seguir" (só fecha o aviso). */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if ("dismiss".equals(a)) {
            c.getSystemService(NotificationManager.class).cancel(i.getIntExtra("nid", 0));
            return;
        }
        if ("ev".equals(a)) {
            try { Jornada.showEvent(c, i); } catch (Exception e) { }
            Jornada.refresh(c);
        }
    }
}
