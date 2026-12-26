package edu.nvu.metallauncher;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/** Offline automatic field-change alarm. A magnetometer cannot identify phones. */
public class MainActivity extends Activity implements SensorEventListener {
    private static final int NAVY = Color.rgb(1, 76, 116);
    private static final int DEEP = Color.rgb(1, 52, 82);
    private static final int ORANGE = Color.rgb(227, 123, 49);
    private static final int LIGHT = Color.rgb(248, 250, 253);
    private static final int MUTED = Color.rgb(83, 101, 120);
    private static final int GREEN = Color.rgb(20, 125, 87);
    private static final int RED = Color.rgb(186, 42, 51);
    private static final int WHITE = Color.WHITE;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MagneticMonitor monitor = new MagneticMonitor();
    private final MagneticMonitor.AlarmGate alarmGate = new MagneticMonitor.AlarmGate();
    private SensorManager sensorManager;
    private Sensor magnetometer;
    private AudioManager audioManager;
    private ToneGenerator tone;
    private boolean foreground, measuring, soundLoop, accurate = true, toneFailed;
    private long lastReadingAt, lastUiAt;
    private TextView status, fieldValue, detail, audioNote, diagnostic;
    private LinearLayout statusCard;
    private String previousState = "", previousDetail = "";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        magnetometer = sensorManager == null ? null : sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().setStatusBarColor(LIGHT);
        getWindow().setNavigationBarColor(LIGHT);
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        showDetector();
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private LinearLayout column() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        return root;
    }
    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(sp);
        t.setTextColor(color); t.setGravity(Gravity.CENTER); t.setLineSpacing(dp(3), 1f);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private void add(LinearLayout parent, View v, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top); parent.addView(v, lp);
    }
    private void showDetector() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); scroll.setBackgroundColor(LIGHT);
        LinearLayout root = column(); root.setGravity(Gravity.CENTER);
        root.setPadding(dp(24), dp(24), dp(24), dp(28));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.nvu_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("Nile Valley University logo");
        root.addView(logo, new LinearLayout.LayoutParams(dp(94), dp(120)));
        add(root, text("Nile Valley University", 22, DEEP, true), 10);
        add(root, text("Faculty of Computers and Artificial Intelligence", 13, MUTED, false), 4);
        add(root, text("NVU Metal Sensor", 29, NAVY, true), 27);
        add(root, text("Automatic detection mode · V4", 14, MUTED, true), 4);
        statusCard = column();
        statusCard.setPadding(dp(18), dp(28), dp(18), dp(28));
        statusCard.setBackground(rounded(DEEP, 22));
        status = text("INITIALIZING", 25, WHITE, true);
        add(statusCard, status, 0);
        fieldValue = text("— µT", 36, WHITE, true);
        add(statusCard, fieldValue, 20);
        detail = text("Automatic calibration", 15, WHITE, false);
        add(statusCard, detail, 12);
        add(root, statusCard, 25);
        audioNote = text("Alarm sound enabled", 13, MUTED, false); add(root, audioNote, 16);
        diagnostic = text("Change — µT  ·  Auto threshold — µT", 12, MUTED, false);
        add(root, diagnostic, 7);
        add(root, text("Magnetic-field changes are not proof of a phone. No alert does not mean a phone is absent.", 13, MUTED, false), 18);
        scroll.addView(root, new ScrollView.LayoutParams(-1,-2));
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
        }
        setContentView(scroll); scroll.requestApplyInsets();
    }

    private void setStatus(String label, String message, int color) {
        // Avoid recreating the card background for every sensor sample.
        if (!previousState.equals(label)) {
            previousState = label;
            status.setText(label);
            statusCard.setBackground(rounded(color, 22));
        }
        if (!previousDetail.equals(message)) {
            previousDetail = message; detail.setText(message);
        }
    }
    private void resetCalibration() {
        monitor.reset(); stopAudio(); fieldValue.setText("— µT");
        diagnostic.setText("Change — µT  ·  Auto threshold — µT");
        setStatus("CALIBRATING…", "Automatic setup. Start away from nearby phones and metal.", DEEP);
    }
    private void startMeasurement() {
        if (!foreground || measuring) return;
        if (magnetometer == null || sensorManager == null) {
            setStatus("SENSOR UNAVAILABLE", "This device has no supported magnetic-field sensor.", RED);
            return;
        }
        accurate = true; resetCalibration(); measuring = true;
        lastReadingAt = SystemClock.elapsedRealtime();
        boolean registered;
        try { registered = sensorManager.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI); }
        catch (RuntimeException ex) { registered = false; }
        if (!registered) {
            measuring = false;
            setStatus("SENSOR UNAVAILABLE", "Android could not activate the sensor. Retrying automatically.", RED);
            handler.removeCallbacks(retry);
            handler.postDelayed(retry, 2500); return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        handler.removeCallbacks(watchdog); handler.postDelayed(watchdog, 1000);
    }
    private final Runnable retry = () -> { if (foreground && !measuring) startMeasurement(); };
    private void stopMeasurement() {
        measuring = false;
        if (sensorManager != null) sensorManager.unregisterListener(this);
        handler.removeCallbacks(watchdog); handler.removeCallbacks(retry);
        monitor.reset(); stopAudio(); fieldValue.setText("— µT");
        diagnostic.setText("Change — µT  ·  Auto threshold — µT");
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (!foreground || !measuring) return;
            if (SystemClock.elapsedRealtime() - lastReadingAt > 4000) {
                stopMeasurement();
                setStatus("NO SENSOR DATA", "Sensor data interrupted. Retrying automatically.", RED);
                handler.postDelayed(retry, 2000); return;
            }
            handler.postDelayed(this, 1000);
        }
    };
    @Override public void onSensorChanged(SensorEvent e) {
        if (!foreground || !measuring || e.sensor.getType() != Sensor.TYPE_MAGNETIC_FIELD || e.values.length < 3) return;
        long now = SystemClock.elapsedRealtime();
        if (now - lastReadingAt > 2000) resetCalibration();
        lastReadingAt = now;
        if (e.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            if (accurate) { monitor.reset(); stopAudio(); fieldValue.setText("— µT"); diagnostic.setText("Change — µT  ·  Auto threshold — µT"); }
            accurate = false;
            setStatus("UNRELIABLE SENSOR", "Waiting for a reliable sensor reading. No reliable detection is available.", RED);
            return;
        }
        if (!accurate) { accurate = true; resetCalibration(); }
        if (!monitor.sample(e.values[0], e.values[1], e.values[2], now)) { resetCalibration(); return; }
        if (now - lastUiAt >= 100) {
            fieldValue.setText(String.format(Locale.US, "%.1f µT", monitor.field()));
            diagnostic.setText(monitor.isCalibrated()
                    ? String.format(Locale.US, "Change %.1f µT  ·  Auto threshold %.1f µT", monitor.deviation(), monitor.threshold())
                    : "Change — µT  ·  Auto threshold — µT");
            boolean muted = audioManager != null && audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
            audioNote.setText(tone == null || toneFailed ? "Alarm sound unavailable on this device."
                    : muted ? "Device media volume is muted." : "Alarm sound enabled · maximum app volume");
            lastUiAt = now;
        }
        updateAlarm();
        if (!monitor.isCalibrated()) {
            if (monitor.isUnstable()) setStatus("UNSTABLE FIELD", "Waiting for stable readings. Automatic calibration is retrying.", DEEP);
            else setStatus("CALIBRATING…", "Automatic setup. Start away from nearby phones and metal.", DEEP);
        } else if (monitor.isAlert()) {
            setStatus("FIELD CHANGE DETECTED", tone == null ? "Audio unavailable. Check the visual alert." : soundLoop
                    ? "Magnetic change confirmed. Short audible alert."
                    : alarmGate.consumed(monitor.eventId())
                        ? "Sound finished. Monitoring the persistent change."
                        : "Magnetic change confirmed. Waiting for the alarm's quiet gap.", RED);
        } else if (monitor.wasRebased()) {
            setStatus("SCANNING", "Baseline updated automatically. Existing objects remain unknown.", GREEN);
        } else {
            setStatus("SCANNING", "Monitoring magnetic-field changes automatically.", GREEN);
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (measuring && sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD && accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            accurate = false;
            monitor.reset(); stopAudio(); fieldValue.setText("— µT");
            diagnostic.setText("Change — µT  ·  Auto threshold — µT");
            setStatus("UNRELIABLE SENSOR", "Waiting for a reliable sensor reading. No reliable detection is available.", RED);
        }
    }
    private boolean alarmEligible() {
        return foreground && measuring && accurate && monitor.isAlert() && tone != null
                && SystemClock.elapsedRealtime() - lastReadingAt <= 1200;
    }
    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            if (!soundLoop || !alarmGate.update(monitor.eventId(), now, alarmEligible())) {
                stopAudio(); return;
            }
            long remaining = alarmGate.remaining(now);
            int duration = (int)Math.min(320, remaining);
            if (duration <= 0) { stopAudio(); return; }
            try { toneFailed = !tone.startTone(ToneGenerator.TONE_DTMF_9, duration); }
            catch (RuntimeException ignored) { toneFailed = true; }
            // Each tone is itself bounded, even if the UI thread stalls.
            handler.postDelayed(this, Math.min(430, remaining));
        }
    };
    private void updateAlarm() {
        long now = SystemClock.elapsedRealtime();
        if (alarmGate.update(monitor.eventId(), now, alarmEligible())) {
            if (!soundLoop) { soundLoop = true; handler.post(pulse); }
        } else if (soundLoop) stopAudio();
    }
    private void stopAudio() {
        soundLoop = false; alarmGate.cancel();
        handler.removeCallbacks(pulse);
        if (tone != null) {
            try { tone.stopTone(); } catch (RuntimeException ignored) {}
        }
    }
    @Override protected void onResume() {
        super.onResume(); foreground = true;
        toneFailed = false;
        if (tone == null) {
            try { tone = new ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME); }
            catch (RuntimeException ignored) { tone = null; }
        }
        audioNote.setText(tone == null ? "Alarm sound unavailable on this device." : "Alarm sound enabled");
        startMeasurement();
    }
    @Override protected void onPause() {
        foreground = false; stopMeasurement();
        if (tone != null) { tone.release(); tone = null; }
        super.onPause();
    }
    @Override protected void onDestroy() {
        foreground = false; stopMeasurement(); handler.removeCallbacksAndMessages(null);
        if (tone != null) { tone.release(); tone = null; }
        super.onDestroy();
    }
}
