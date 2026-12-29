package com.example.amdclient.robolectric;

import static org.junit.Assert.assertEquals;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.example.amdclient.Notifications;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowNotificationManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class NotificationsTest {
    private final Context ctx = ApplicationProvider.getApplicationContext();

    private ShadowNotificationManager notifications() {
        return Shadows.shadowOf((NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE));
    }

    @Test
    public void sameTitleUpdatesItsNotificationInsteadOfCreatingDuplicate() {
        int id = "/a.html".hashCode() & 0x7fffffff;
        Notifications.post(ctx, "/a.html", "Новая серия: A", "Серия 2", "https://amd.online/a.html");
        Notifications.post(ctx, "/a.html", "Новая серия: A", "Серия 3", "https://amd.online/a.html");

        assertEquals(1, notifications().size());
        Notification n = notifications().getNotification(id);
        assertEquals("Новая серия: A", n.extras.getString(Notification.EXTRA_TITLE));
        assertEquals("Серия 3", n.extras.getString(Notification.EXTRA_TEXT));
    }

    @Test
    public void differentTitlesGetSeparateNotifications() {
        Notifications.post(ctx, "/a.html", "Новая серия: A", "Серия 2", "https://amd.online/a.html");
        Notifications.post(ctx, "/b.html", "Новая серия: B", "Серия 7", "https://amd.online/b.html");

        assertEquals(2, notifications().size());
        assertEquals("Новая серия: A",
                notifications().getNotification("/a.html".hashCode() & 0x7fffffff)
                        .extras.getString(Notification.EXTRA_TITLE));
        assertEquals("Новая серия: B",
                notifications().getNotification("/b.html".hashCode() & 0x7fffffff)
                        .extras.getString(Notification.EXTRA_TITLE));
    }
}
