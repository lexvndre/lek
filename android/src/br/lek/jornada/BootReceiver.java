package br.lek.jornada;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Depois de reiniciar o celular, os alarmes somem: reagenda a partir do último estado. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        Jornada.refresh(c);
    }
}
