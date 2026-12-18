package git.artdeell.mojo.nusa;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.Locale;

/** Lencana FPS + suhu yang bisa digeser, dibuat khusus untuk Nusa. */
public final class NusaOverlay {
    private static final int GREEN = 0xFF4CD964;
    private static final int YELLOW = 0xFFFFCC00;
    private static final int RED = 0xFFFF453A;
    private static final int GRAY = 0xFF8E8E93;

    private static Handler sHandler;
    private static Runnable sTick;
    private static TextView sView;
    private static long sLastTime;

    private NusaOverlay() {}

    public static void attach(final Activity activity) {
        detach();
        ViewGroup root = activity.findViewById(android.R.id.content);
        if (root == null) return;

        final float density = activity.getResources().getDisplayMetrics().density;
        final TextView tv = new TextView(activity);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(0xFFFFFFFF);
        tv.setText("\u25CF -- FPS");
        int padH = (int) (12 * density);
        int padV = (int) (6 * density);
        tv.setPadding(padH, padV, padH, padV);
        tv.setElevation(8 * density);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xB3000000);
        bg.setCornerRadius(14 * density);
        bg.setStroke((int) Math.max(1, density), 0x40FFFFFF);
        tv.setBackground(bg);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        lp.leftMargin = (int) (12 * density);
        lp.topMargin = (int) (12 * density);

        // geser dengan jari
        tv.setOnTouchListener(new View.OnTouchListener() {
            private float dx, dy;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = v.getX() - e.getRawX();
                        dy = v.getY() - e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        v.setX(e.getRawX() + dx);
                        v.setY(e.getRawY() + dy);
                        return true;
                    default:
                        return true;
                }
            }
        });

        root.addView(tv, lp);
        sView = tv;
        sHandler = new Handler(Looper.getMainLooper());
        sLastTime = SystemClock.elapsedRealtime();
        FpsMeter.drain();

        sTick = new Runnable() {
            @Override
            public void run() {
                if (sView == null) return;
                update(activity);
                sHandler.postDelayed(this, 1000);
            }
        };
        sHandler.postDelayed(sTick, 1000);
    }

    public static void detach() {
        if (sHandler != null && sTick != null) sHandler.removeCallbacks(sTick);
        if (sView != null && sView.getParent() instanceof ViewGroup) {
            ((ViewGroup) sView.getParent()).removeView(sView);
        }
        sView = null;
        sTick = null;
        sHandler = null;
    }

    private static void update(Activity activity) {
        long now = SystemClock.elapsedRealtime();
        int frames = FpsMeter.drain();
        float fps = frames * 1000f / Math.max(1L, now - sLastTime);
        sLastTime = now;

        boolean known = FpsMeter.hasSeenFrame();
        float temp = batteryTemp(activity);
        boolean throttled = isThrottled(activity);
        boolean hot = !Float.isNaN(temp) && temp >= 45f;

        int dot = GRAY;
        if (known) dot = fps >= 50 ? GREEN : (fps >= 30 ? YELLOW : RED);

        SpannableStringBuilder sb = new SpannableStringBuilder("\u25CF");
        sb.setSpan(new ForegroundColorSpan(dot), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(" ").append(known ? String.valueOf(Math.round(fps)) : "--").append(" FPS");
        if (!Float.isNaN(temp)) {
            sb.append(String.format(Locale.US, "  %.1f\u00B0C", temp));
        }
        if (throttled) sb.append("  THROTTLE");
        else if (hot) sb.append("  PANAS");
        sView.setText(sb);
    }

    private static float batteryTemp(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return Float.NaN;
        int t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
        return t < 0 ? Float.NaN : t / 10f;
    }

    private static boolean isThrottled(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE;
    }
}
