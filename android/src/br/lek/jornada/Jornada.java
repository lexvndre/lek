package br.lek.jornada;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/**
 * Notificações e agenda da Jornada. O app web calcula os eventos (fases, benefícios,
 * marcos, apoio) e manda pela ponte; aqui eles viram alarmes, a notificação fixa e o widget.
 */
public final class Jornada {
    static final String PREFS = "jornada";
    static final String CH_EV = "eventos";
    static final String CH_ON = "andamento";
    static final int ONGOING_ID = 1;
    static final int MAX_ALARMS = 40;
    static final int COLOR = 0xFFF2A93B;

    private Jornada() { }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, 0); }

    static JSONObject state(Context c) {
        String s = prefs(c).getString("state", null);
        if (s == null) return null;
        try { return new JSONObject(s); } catch (Exception e) { return null; }
    }

    static boolean canNotify(Context c) {
        return Build.VERSION.SDK_INT < 33
            || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }

    /** Reaplica tudo a partir do último estado salvo: alarmes, notificação fixa e widget. */
    static void refresh(Context c) {
        JSONObject o = state(c);
        if (o == null) return;
        try { channels(c); } catch (Exception e) { }
        try { schedule(c, o); } catch (Exception e) { }
        try { ongoing(c, o); } catch (Exception e) { }
        try { JornadaWidget.updateAll(c); } catch (Exception e) { }
    }

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ev = new NotificationChannel(CH_EV, "Fases, benefícios e apoio", NotificationManager.IMPORTANCE_DEFAULT);
        ev.setDescription("Avisos quando muda a fase, sai um benefício, bate um marco e o lembrete da corrente.");
        nm.createNotificationChannel(ev);
        NotificationChannel on = new NotificationChannel(CH_ON, "Metas em andamento", NotificationManager.IMPORTANCE_LOW);
        on.setDescription("Cronômetro do jejum e dias sem açúcar e sem café, com botões.");
        on.setShowBadge(false);
        nm.createNotificationChannel(on);
    }

    static Notification.Builder builder(Context c, String channel) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, channel) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat).setColor(COLOR);
        return b;
    }

    /** Abre o app e, se houver, entrega uma ação ao app web (urge:fast, end:fast, open...). */
    static PendingIntent openIntent(Context c, String act, int req) {
        Intent i = new Intent(c, MainActivity.class);
        i.setAction("act:" + act);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static Notification.Action action(Context c, String label, PendingIntent pi) {
        return new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_stat), label, pi).build();
    }

    // ---------------- alarmes ----------------
    static PendingIntent alarmIntent(Context c, int i, JSONObject ev) {
        Intent it = new Intent(c, AlarmReceiver.class);
        it.setAction("ev");
        if (ev != null) {
            it.putExtra("title", ev.optString("title"));
            it.putExtra("text", ev.optString("text"));
            JSONArray acts = ev.optJSONArray("acts");
            it.putExtra("acts", acts == null ? "[]" : acts.toString());
            it.putExtra("nid", 1000 + (int) ((ev.optLong("at") / 60000L) % 100000L));
        }
        int flags = PendingIntent.FLAG_IMMUTABLE | (ev == null ? PendingIntent.FLAG_NO_CREATE : PendingIntent.FLAG_UPDATE_CURRENT);
        return PendingIntent.getBroadcast(c, 100 + i, it, flags);
    }

    static void schedule(Context c, JSONObject o) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        SharedPreferences p = prefs(c);
        int old = p.getInt("nAlarms", 0);
        for (int i = 0; i < Math.max(old, MAX_ALARMS); i++) {
            PendingIntent pi = alarmIntent(c, i, null);
            if (pi != null) { am.cancel(pi); pi.cancel(); }
        }
        JSONArray evs = o.optBoolean("notif", true) ? o.optJSONArray("events") : null;
        int n = 0;
        long now = System.currentTimeMillis();
        if (evs != null) {
            for (int i = 0; i < evs.length() && n < MAX_ALARMS; i++) {
                JSONObject ev = evs.optJSONObject(i);
                if (ev == null) continue;
                long at = ev.optLong("at");
                if (at <= now) continue;
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(c, n, ev));
                n++;
            }
        }
        p.edit().putInt("nAlarms", n).apply();
    }

    /** Mostra um aviso agendado, com os botões que o app web pediu. */
    static void showEvent(Context c, Intent it) {
        if (!canNotify(c)) return;
        channels(c);
        int nid = it.getIntExtra("nid", 1000);
        String title = it.getStringExtra("title");
        String text = it.getStringExtra("text");
        Notification.Builder b = builder(c, CH_EV)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openIntent(c, "open", nid * 4));
        try {
            JSONArray acts = new JSONArray(it.getStringExtra("acts"));
            for (int j = 0; j < acts.length() && j < 3; j++) {
                JSONArray a = acts.optJSONArray(j);
                if (a == null) continue;
                String label = a.optString(0), act = a.optString(1);
                PendingIntent pi;
                if ("dismiss".equals(act)) {
                    Intent d = new Intent(c, AlarmReceiver.class).setAction("dismiss").putExtra("nid", nid);
                    pi = PendingIntent.getBroadcast(c, nid * 4 + 1 + j, d, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                } else {
                    pi = openIntent(c, act, nid * 4 + 1 + j);
                }
                b.addAction(action(c, label, pi));
            }
        } catch (Exception e) { }
        c.getSystemService(NotificationManager.class).notify(nid, b.build());
    }

    // ---------------- notificação fixa ----------------
    static String phase(JSONObject g, double hours) {
        JSONArray ph = g.optJSONArray("phases");
        String name = "";
        if (ph == null) return name;
        for (int i = 0; i < ph.length(); i++) {
            JSONArray p = ph.optJSONArray(i);
            if (p != null && hours >= p.optDouble(0)) name = p.optString(1);
        }
        return name;
    }

    static String dur(long ms) {
        if (ms < 0) ms = 0;
        long d = ms / 86400000L, h = (ms % 86400000L) / 3600000L, m = (ms % 3600000L) / 60000L;
        if (d > 0) return d + "d " + h + "h";
        return h + "h" + (m < 10 ? "0" : "") + m;
    }

    static String hhmm(long t) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(t);
        int h = k.get(Calendar.HOUR_OF_DAY), m = k.get(Calendar.MINUTE);
        return (h < 10 ? "0" : "") + h + ":" + (m < 10 ? "0" : "") + m;
    }

    static String abLine(String label, JSONObject g, long now) {
        if (g == null) return null;
        long ms = now - g.optLong("start");
        return label + " " + dur(ms) + " · " + phase(g, ms / 3600000.0).toLowerCase();
    }

    static void ongoing(Context c, JSONObject o) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        JSONObject w = o.optJSONObject("w");
        JSONObject fast = w == null ? null : w.optJSONObject("fast");
        JSONObject sug = w == null ? null : w.optJSONObject("sugar");
        JSONObject caf = w == null ? null : w.optJSONObject("coffee");
        if (!o.optBoolean("notif", true) || !canNotify(c) || (fast == null && sug == null && caf == null)) {
            nm.cancel(ONGOING_ID);
            return;
        }
        long now = System.currentTimeMillis();
        StringBuilder text = new StringBuilder();
        String title;
        Notification.Builder b = builder(c, CH_ON).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(openIntent(c, "open", 2));
        if (fast != null) {
            long st = fast.optLong("start");
            int goal = fast.optInt("goal", 16);
            double h = (now - st) / 3600000.0;
            title = "Jejum · " + phase(fast, h).toLowerCase();
            b.setUsesChronometer(true).setWhen(st).setShowWhen(true);
            text.append(h < goal ? "Meta " + goal + "h às " + hhmm(st + goal * 3600000L) : "Meta de " + goal + "h cumprida");
        } else {
            title = "Jornada";
            b.setShowWhen(false);
        }
        String s1 = abLine("Açúcar", sug, now), s2 = abLine("Café", caf, now);
        if (s1 != null) { if (text.length() > 0) text.append("\n"); text.append(s1); }
        if (s2 != null) { if (text.length() > 0) text.append("\n"); text.append(s2); }
        int chain = w.optInt("chain", 0);
        if (chain > 0) title += " · corrente " + chain + "d";
        String t = text.toString();
        b.setContentTitle(title).setContentText(t.replace("\n", " · ")).setStyle(new Notification.BigTextStyle().bigText(t));
        if (fast != null) b.addAction(action(c, "Fome", openIntent(c, "urge:fast", 3)));
        if (sug != null) b.addAction(action(c, "Vontade de doce", openIntent(c, "urge:sugar", 4)));
        if (caf != null) b.addAction(action(c, "Vontade de café", openIntent(c, "urge:coffee", 5)));
        nm.notify(ONGOING_ID, b.build());
    }
}
