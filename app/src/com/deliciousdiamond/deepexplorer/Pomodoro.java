package com.deliciousdiamond.deepexplorer;

import android.os.Handler;
import android.os.Looper;

/** Tiny shared Pomodoro timer; keeps running while the page is closed. */
final class Pomodoro {
    static final int TOTAL = 25 * 60;
    static int remaining = TOTAL;
    static boolean running;
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            if (remaining > 0) remaining--;
            if (remaining <= 0) {
                running = false;
                return;
            }
            handler.postDelayed(this, 1000);
        }
    };

    private Pomodoro() {
    }

    static void toggle() {
        if (running) {
            running = false;
            handler.removeCallbacks(ticker);
        } else {
            if (remaining <= 0) remaining = TOTAL;
            running = true;
            handler.postDelayed(ticker, 1000);
        }
    }

    static void reset() {
        running = false;
        handler.removeCallbacks(ticker);
        remaining = TOTAL;
    }

    static String formatted() {
        int seconds = Math.max(0, remaining);
        return String.format(java.util.Locale.US, "%02d:%02d", seconds / 60, seconds % 60);
    }
}
