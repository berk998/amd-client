package com.example.amdclient;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

public final class Notifications {
    public static final String CHANNEL = "amd_episodes";

    public static void ensure(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (m == null) return;
        if (m.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Новые серии аниме",
                    NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Уведомления о новых сериях выбранных тайтлов");
            m.createNotificationChannel(ch);
        }
    }

    /** key — стабильный идентификатор тайтла: новая серия обновляет его уведомление, а не создаёт дубль. */
    public static void post(Context c, String key, String title, String text, String url) {
        ensure(c);
        Intent i = new Intent(c, MainActivity.class);
        if (url != null) i.putExtra("url", url);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        int id = key == null ? 1 : (key.hashCode() & 0x7fffffff);
        PendingIntent pi = PendingIntent.getActivity(c, id, i, flags);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pi);
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (m != null) m.notify(id, b.build());
    }
}
