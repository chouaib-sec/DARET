package ma.daret.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import java.util.Calendar;

public final class Reminders {
    private static final String CHANNEL = "daret_reminders";
    private static final String ACTION = "ma.daret.app.REMIND";
    private static final int ALARM_ID = 410;
    private Reminders() {}
    private static long user(Context c) { return c.getSharedPreferences("session", 0).getLong("user_id", -1); }
    public static boolean enabled(Context c, long user) {
        return user > 0 && c.getSharedPreferences("reminders", 0).getBoolean("enabled_" + user, false);
    }
    public static boolean permitted(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm != null && nm.areNotificationsEnabled();
    }
    public static void setEnabled(Context c, long user, boolean enabled) {
        c.getSharedPreferences("reminders", 0).edit().putBoolean("enabled_" + user, enabled).apply();
        if (enabled) { channel(c); sync(c); } else cancel(c);
    }
    private static void channel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Rappels DARET", NotificationManager.IMPORTANCE_DEFAULT));
        }
    }
    private static Intent alarmIntent(Context c) { return new Intent(c, ReminderReceiver.class).setAction(ACTION); }
    public static void sync(Context c) {
        if (!enabled(c, user(c)) || !permitted(c)) { cancel(c); return; }
        channel(c);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent existing = PendingIntent.getBroadcast(c, ALARM_ID, alarmIntent(c),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (existing != null) return;
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, 9); next.set(Calendar.MINUTE, 0); next.set(Calendar.SECOND, 0); next.set(Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis()) next.add(Calendar.DAY_OF_YEAR, 1);
        PendingIntent pi = PendingIntent.getBroadcast(c, ALARM_ID, alarmIntent(c), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), AlarmManager.INTERVAL_DAY, pi);
    }
    public static void cancel(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, ALARM_ID, alarmIntent(c), PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (am != null && pi != null) { am.cancel(pi); pi.cancel(); }
    }
    public static void show(Context c, String title, String text) {
        if (!enabled(c, user(c)) || !permitted(c)) return;
        channel(c);
        Intent open = new Intent(c, DashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 411, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
        c.getSystemService(NotificationManager.class).notify(411, n);
    }
    public static void check(Context c) {
        long user = user(c);
        if (!enabled(c, user) || !permitted(c)) return;
        DaretDatabase db = new DaretDatabase(c);
        try (Cursor groups = db.groups(user)) {
            while (groups.moveToNext()) {
                long group = groups.getLong(groups.getColumnIndexOrThrow("_id"));
                int cycle = db.currentCycle(group);
                if (cycle == 0) continue;
                String name = groups.getString(groups.getColumnIndexOrThrow("title"));
                try (Cursor members = db.contributionStatus(group, cycle)) {
                    while (members.moveToNext()) {
                        if (members.getLong(members.getColumnIndexOrThrow("user_id")) == user &&
                                members.isNull(members.getColumnIndexOrThrow("contribution_id"))) {
                            show(c, "Rappel de contribution", name + " · Cycle " + cycle); return;
                        }
                    }
                }
                try (Cursor members = db.members(group)) {
                    while (members.moveToNext()) {
                        if (members.getLong(members.getColumnIndexOrThrow("user_id")) == user &&
                                members.getInt(members.getColumnIndexOrThrow("position")) == cycle && !db.payoutConfirmed(group, cycle)) {
                            show(c, "Votre tour de versement", name + " · Cycle " + cycle); return;
                        }
                    }
                }
            }
        } finally { db.close(); }
    }
}
