package eg.wessampharmacy.app;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.Iterator;

public class ReminderUtil {
    static final String PREFS = "wa_reminders";
    static final String KEY = "specs";
    static final String CHANNEL = "doses";
    static final String ACTION = "eg.wessampharmacy.app.DOSE";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "مواعيد العلاج", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("تذكير بمواعيد جرعات العلاج الشهري");
                nm.createNotificationChannel(ch);
            }
        }
    }

    static JSONObject readSpecs(Context c) {
        try { return new JSONObject(prefs(c).getString(KEY, "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static void saveSpecs(Context c, JSONObject specs) {
        // cancel alarms that are no longer in the new set
        JSONObject old = readSpecs(c);
        Iterator<String> it = old.keys();
        while (it.hasNext()) {
            String id = it.next();
            if (!specs.has(id)) cancelOne(c, id);
        }
        prefs(c).edit().putString(KEY, specs.toString()).apply();
    }

    static long nextMillis(String time) {
        try {
            String[] p = time.split(":");
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(p[0]));
            cal.set(Calendar.MINUTE, Integer.parseInt(p[1]));
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1);
            return cal.getTimeInMillis();
        } catch (Exception e) { return System.currentTimeMillis() + 3600000; }
    }

    static void scheduleOne(Context c, String id, String time) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, DoseReceiver.class).setAction(ACTION).putExtra("id", id);
        PendingIntent pi = PendingIntent.getBroadcast(c, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long at = nextMillis(time);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Throwable t) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); } catch (Throwable ignored) {}
        }
    }

    static void cancelOne(Context c, String id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, DoseReceiver.class).setAction(ACTION).putExtra("id", id);
        PendingIntent pi = PendingIntent.getBroadcast(c, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try { am.cancel(pi); pi.cancel(); } catch (Throwable ignored) {}
    }

    static void scheduleAll(Context c) {
        ensureChannel(c);
        JSONObject specs = readSpecs(c);
        Iterator<String> it = specs.keys();
        while (it.hasNext()) {
            String id = it.next();
            try { scheduleOne(c, id, specs.getJSONObject(id).getString("time")); } catch (Exception ignored) {}
        }
    }
}
