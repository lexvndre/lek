package br.lek.jornada;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

/** Widget da tela inicial: cronômetro do jejum, dias sem açúcar e sem café, corrente e botões. */
public class JornadaWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        if (Jornada.state(c) != null) Jornada.refresh(c);
        else updateAll(c);
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, JornadaWidget.class));
        if (ids == null || ids.length == 0) return;
        m.updateAppWidget(ids, build(c));
    }

    static RemoteViews build(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        JSONObject o = Jornada.state(c);
        JSONObject w = o == null ? null : o.optJSONObject("w");
        long now = System.currentTimeMillis();
        JSONObject fast = w == null ? null : w.optJSONObject("fast");
        JSONObject sug = w == null ? null : w.optJSONObject("sugar");
        JSONObject caf = w == null ? null : w.optJSONObject("coffee");

        if (fast != null) {
            long st = fast.optLong("start");
            int goal = fast.optInt("goal", 16);
            double h = (now - st) / 3600000.0;
            v.setTextViewText(R.id.w_flabel, "JEJUM");
            v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime() - (now - st), null, true);
            v.setTextViewText(R.id.w_fsub, Jornada.phase(fast, h) + (h < goal ? " · meta " + goal + "h às " + Jornada.hhmm(st + goal * 3600000L) : " · meta cumprida"));
        } else {
            long last = w == null ? 0 : w.optLong("lastEnd");
            v.setTextViewText(R.id.w_flabel, last > 0 ? "COMENDO HÁ" : "JEJUM");
            if (last > 0) v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime() - (now - last), null, true);
            else v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime(), null, false);
            v.setTextViewText(R.id.w_fsub, "Toque para começar o próximo jejum");
        }
        line(v, R.id.w_sug, Jornada.abLine("Açúcar", sug, now), "Zero açúcar: não começou");
        line(v, R.id.w_caf, Jornada.abLine("Café", caf, now), caf == null && sug == null ? null : "Zero café: não começou");

        int chain = w == null ? 0 : w.optInt("chain", 0);
        boolean done = w != null && w.optBoolean("todayDone");
        v.setTextViewText(R.id.w_chain, chain > 0 ? "corrente " + chain + "d" + (done ? " · hoje ✓" : "") : (done ? "hoje ✓" : ""));

        v.setOnClickPendingIntent(R.id.w_root, Jornada.openIntent(c, "open", 20));
        v.setOnClickPendingIntent(R.id.w_bf, Jornada.openIntent(c, fast != null ? "urge:fast" : "open", 21));
        v.setOnClickPendingIntent(R.id.w_bs, Jornada.openIntent(c, "urge:sugar", 22));
        v.setOnClickPendingIntent(R.id.w_bc, Jornada.openIntent(c, "urge:coffee", 23));
        v.setViewVisibility(R.id.w_bs, sug != null ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.w_bc, caf != null ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.w_bf, fast != null ? "Fome" : "Abrir");
        return v;
    }

    static void line(RemoteViews v, int id, String text, String fallback) {
        String t = text != null ? text : fallback;
        v.setViewVisibility(id, t == null ? View.GONE : View.VISIBLE);
        if (t != null) v.setTextViewText(id, t);
    }
}
