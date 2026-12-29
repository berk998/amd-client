package com.example.amdclient.robolectric;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.media.AudioManager;
import android.view.MotionEvent;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;

import com.example.amdclient.PlayerGestureController;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAudioManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class PlayerGestureControllerRobolectricTest {
    private final Context ctx = ApplicationProvider.getApplicationContext();

    private static MotionEvent event(int action, float x, float y) {
        long now = android.os.SystemClock.uptimeMillis();
        return MotionEvent.obtain(now, now, action, x, y, 0);
    }

    @Test
    public void leftHorizontalSwipeRaisesWindowBrightness() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.getWindow().getAttributes().screenBrightness = 0.3f;
        View view = new View(activity);
        view.layout(0, 0, 1000, 600);
        final int[] hud = new int[2];
        PlayerGestureController c = new PlayerGestureController(ctx, (side, percent) -> {
            hud[0] = side;
            hud[1] = percent;
        });

        c.onTouch(view, event(MotionEvent.ACTION_DOWN, 100, 300));
        assertTrue(c.onTouch(view, event(MotionEvent.ACTION_MOVE, 325, 300)));

        float expected = PlayerGestureController.nextBrightness(0.3f, 225, 1000);
        assertEquals(expected, activity.getWindow().getAttributes().screenBrightness, 0.001f);
        assertEquals(PlayerGestureController.SIDE_BRIGHTNESS, hud[0]);
        assertEquals(Math.round(expected * 100f), hud[1]);
    }

    @Test
    public void rightHorizontalSwipeChangesMusicVolume() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        ShadowAudioManager shadow = (ShadowAudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        shadow.setStreamVolume(8);
        shadow.setStreamMaxVolume(16);
        View view = new View(activity);
        view.layout(0, 0, 1000, 600);
        final int[] hud = new int[2];
        PlayerGestureController c = new PlayerGestureController(ctx, (side, percent) -> {
            hud[0] = side;
            hud[1] = percent;
        });

        c.onTouch(view, event(MotionEvent.ACTION_DOWN, 900, 300));
        assertTrue(c.onTouch(view, event(MotionEvent.ACTION_MOVE, 675, 300)));

        int expected = PlayerGestureController.nextVolume(8, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), -225, 1000);
        assertEquals(expected, am.getStreamVolume(AudioManager.STREAM_MUSIC));
        assertEquals(PlayerGestureController.SIDE_VOLUME, hud[0]);
    }

    @Test
    public void verticalSwipeIsNotConsumed() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        View view = new View(activity);
        view.layout(0, 0, 1000, 600);
        PlayerGestureController c = new PlayerGestureController(ctx, null);

        c.onTouch(view, event(MotionEvent.ACTION_DOWN, 100, 100));
        assertEquals(false, c.onTouch(view, event(MotionEvent.ACTION_MOVE, 105, 300)));
    }
}
