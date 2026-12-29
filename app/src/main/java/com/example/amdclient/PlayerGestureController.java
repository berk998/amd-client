package com.example.amdclient;

import android.app.Activity;
import android.content.Context;
import android.media.AudioManager;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/** Горизонтальные жесты в плеере: слева — яркость окна, справа — громкость музыки. */
public final class PlayerGestureController implements View.OnTouchListener {
    public static final int SIDE_NONE = 0;
    public static final int SIDE_BRIGHTNESS = 1;
    public static final int SIDE_VOLUME = 2;

    private static final float MIN_BRIGHTNESS = 0.05f;
    private static final float FULL_RANGE_WIDTH = 0.75f; // 75% ширины = полный диапазон

    public interface Callback {
        void onGesture(int side, int percent);
    }

    private final Context context;
    private final Callback callback;
    private final int slopPx;
    private float startX, startY, lastX;
    private int side = SIDE_NONE;
    private boolean active;
    private float brightness = -1f;
    private int volume = -1;

    public PlayerGestureController(Context c, Callback cb) {
        this.context = c;
        this.callback = cb;
        this.slopPx = Math.round(8f * c.getResources().getDisplayMetrics().density);
    }

    public static int sideOf(float x, int width) {
        if (width <= 0) return SIDE_NONE;
        return x < width / 2f ? SIDE_BRIGHTNESS : SIDE_VOLUME;
    }

    public static boolean isHorizontal(float dx, float dy, int slop) {
        return Math.abs(dx) >= slop && Math.abs(dx) > Math.abs(dy) * 1.2f;
    }

    public static float nextBrightness(float current, float dx, int width) {
        if (width <= 0) return current;
        float next = current + dx / (width * FULL_RANGE_WIDTH);
        return Math.max(MIN_BRIGHTNESS, Math.min(1f, next));
    }

    public static int nextVolume(int current, int max, float dx, int width) {
        if (width <= 0 || max <= 0) return current;
        int delta = Math.round(dx / (width * FULL_RANGE_WIDTH) * max);
        return Math.max(0, Math.min(max, current + delta));
    }

    /** true = жест обработан, событие не отдаётся WebView / видео. */
    @Override
    public boolean onTouch(View v, MotionEvent e) {
        int width = v.getWidth();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = e.getX();
                startY = e.getY();
                lastX = startX;
                side = SIDE_NONE;
                active = false;
                return false;
            case MotionEvent.ACTION_MOVE: {
                float dxTotal = e.getX() - startX;
                float dyTotal = e.getY() - startY;
                if (!active) {
                    if (side == SIDE_NONE) side = sideOf(startX, width);
                    if (side == SIDE_NONE || !isHorizontal(dxTotal, dyTotal, slopPx)) return false;
                    active = true;
                    brightness = side == SIDE_BRIGHTNESS ? currentBrightness(v) : -1f;
                    volume = side == SIDE_VOLUME ? currentVolume() : -1;
                    // Первый MOVE применяет весь накопленный dx — короткий свайп не теряется.
                    lastX = startX;
                }
                float dx = e.getX() - lastX;
                lastX = e.getX();
                int percent;
                if (side == SIDE_BRIGHTNESS) {
                    brightness = nextBrightness(brightness, dx, width);
                    if (v.getContext() instanceof Activity) {
                        Activity a = (Activity) v.getContext();
                        WindowManager.LayoutParams lp = a.getWindow().getAttributes();
                        lp.screenBrightness = brightness;
                        a.getWindow().setAttributes(lp);
                    }
                    percent = Math.round(brightness * 100f);
                } else {
                    AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                    int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    volume = nextVolume(volume, max, dx, width);
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0);
                    percent = max > 0 ? Math.round(volume * 100f / max) : 0;
                }
                if (callback != null) callback.onGesture(side, percent);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean handled = active;
                active = false;
                side = SIDE_NONE;
                return handled;
            }
            default:
                return false;
        }
    }

    public boolean isActive() {
        return active;
    }

    private float currentBrightness(View v) {
        if (v.getContext() instanceof Activity) {
            float b = ((Activity) v.getContext()).getWindow().getAttributes().screenBrightness;
            if (b >= 0f) return b;
        }
        try {
            int sys = Settings.System.getInt(context.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 128);
            return Math.max(MIN_BRIGHTNESS, sys / 255f);
        } catch (Exception ignored) {
            return 0.5f;
        }
    }

    private int currentVolume() {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        return am.getStreamVolume(AudioManager.STREAM_MUSIC);
    }
}
