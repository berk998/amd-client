package com.example.amdclient;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Компактный индикатор яркости/громкости при жесте в плеере. */
public final class PlayerHud extends LinearLayout
        implements PlayerGestureController.Callback, Runnable {
    private final TextView label;
    private final ProgressBar bar;

    public PlayerHud(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(14 * d);
        setPadding(pad, pad / 2, pad, pad / 2);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(210, 14, 18, 28));
        bg.setCornerRadius(pad * 0.6f);
        setBackground(bg);

        label = new TextView(c);
        label.setTextColor(Color.WHITE);
        label.setTextSize(15f);
        label.setGravity(Gravity.CENTER);
        addView(label);

        bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        addView(bar, new LayoutParams(Math.round(120 * d), LayoutParams.WRAP_CONTENT));
        setVisibility(View.GONE);
    }

    @Override
    public void onGesture(int side, int percent) {
        show(side, percent);
    }

    public void show(int side, int percent) {
        int value = Math.max(0, Math.min(100, percent));
        label.setText((side == PlayerGestureController.SIDE_BRIGHTNESS ? "☀ " : "🔊 ") + value + "%");
        bar.setProgress(value);
        setVisibility(View.VISIBLE);
        removeCallbacks(this);
        postDelayed(this, 700);
    }

    @Override
    public void run() {
        setVisibility(View.GONE);
    }
}
