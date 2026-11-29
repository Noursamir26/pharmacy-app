package eg.wessampharmacy.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import org.json.JSONObject;

public class DoseReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String id = intent != null ? intent.getStringExtra("id") : null;
        if (id == null) return;
        try {
            JSONObject specs = ReminderUtil.readSpecs(c);
            if (!specs.has(id)) return; // plan removed - do not fire, do not re-arm
            JSONObject spec = specs.getJSONObject(id);
            ReminderUtil.ensureChannel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Notification n;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                n = new Notification.Builder(c, ReminderUtil.CHANNEL)
                        .setSmallIcon(c.getApplicationInfo().icon)
                        .setContentTitle(spec.optString("title", "حان موعد علاجك"))
                        .setContentText(spec.optString("body", ""))
                        .setStyle(new Notification.BigTextStyle().bigText(spec.optString("body", "")))
                        .setAutoCancel(true)
                        .build();
            } else {
                n = new Notification.Builder(c)
                        .setSmallIcon(c.getApplicationInfo().icon)
                        .setContentTitle(spec.optString("title", "حان موعد علاجك"))
                        .setContentText(spec.optString("body", ""))
                        .setPriority(Notification.PRIORITY_HIGH)
                        .setDefaults(Notification.DEFAULT_ALL)
                        .setAutoCancel(true)
                        .build();
            }
            if (nm != null) nm.notify(id.hashCode(), n);
            // re-arm for the same time tomorrow
            ReminderUtil.scheduleOne(c, id, spec.getString("time"));
        } catch (Throwable ignored) {}
    }
}
