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
import android.widget.Button;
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
    private final MagneticMonitor.AlarmLatch alarmLatch = new MagneticMonitor.AlarmLatch();
    private SensorManager sensorManager;
    private Sensor magnetometer;
    private AudioManager audioManager;
    private ToneGenerator tone;
    private boolean foreground, measuring, soundLoop, accurate = true, toneFailed;
    private boolean requested; // Explicit START only; retries may never override STOP.
    private Button startButton, stopButton;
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
        add(root, text("Manual alarm stop · V6", 14, MUTED, true), 4);
        statusCard = column();
        statusCard.setPadding(dp(18), dp(28), dp(18), dp(28));
        statusCard.setBackground(rounded(DEEP, 22));
        status = text("READY", 25, WHITE, true);
        add(statusCard, status, 0);
        fieldValue = text("— µT", 36, WHITE, true);
        add(statusCard, fieldValue, 20);
        detail = text("Press START to calibrate and scan. END / STOP silences the alarm.", 15, WHITE, false);
        add(statusCard, detail, 12);
        add(root, statusCard, 25);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        startButton = controlButton("START", GREEN);
        stopButton = controlButton("END / STOP", RED);
        LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(0, dp(56), 1);
        first.rightMargin = dp(10);
        controls.addView(startButton, first);
        controls.addView(stopButton, new LinearLayout.LayoutParams(0, dp(56), 1));
        add(root, controls, 18);
        startButton.setOnClickListener(v -> beginSession());
        stopButton.setOnClickListener(v -> endSession());
        updateControls();
        audioNote = text("Alarm off until START", 13, MUTED, false); add(root, audioNote, 16);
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

    private Button controlButton(String label, int color) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false);
        b.setTextSize(16); b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(WHITE);
        b.setBackground(rounded(color, 14));
        b.setMinHeight(dp(48));
        return b;
    }
    private void updateControls() {
        startButton.setEnabled(!requested);
        startButton.setAlpha(requested ? 0.45f : 1f);
        stopButton.setEnabled(requested);
        stopButton.setAlpha(requested ? 1f : 0.45f);
    }
    private void beginSession() {
        if (!foreground || requested) return;
        requested = true;
        alarmLatch.start();
        updateControls();
        audioNote.setText(tone == null ? "Alarm sound unavailable on this device." : "Alarm sound enabled · maximum app volume");
        startMeasurement();
    }
    private void endSession() {
        // Disable the session before canceling callbacks or unregistering sensors.
        requested = false;
        alarmLatch.stop();
        stopMeasurement();
        updateControls();
        setStatus("STOPPED", "Detection and alarm stopped. Press START to begin again.", DEEP);
        audioNote.setText("Alarm off until START");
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
        if (!foreground || !requested || measuring || alarmLatch.isLatched()) return;
        if (magnetometer == null || sensorManager == null) {
            requested = false;
            alarmLatch.stop();
            updateControls();
            audioNote.setText("Alarm off · sensor unavailable");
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
    private final Runnable retry = () -> { if (foreground && requested && !measuring) startMeasurement(); };
    private void haltSensor() {
        measuring = false;
        if (sensorManager != null) sensorManager.unregisterListener(this);
        handler.removeCallbacks(watchdog); handler.removeCallbacks(retry);
    }
    private void stopMeasurement() {
        haltSensor();
        monitor.reset(); stopAudio(); fieldValue.setText("— µT");
        diagnostic.setText("Change — µT  ·  Auto threshold — µT");
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (!foreground || !requested || !measuring) return;
            if (SystemClock.elapsedRealtime() - lastReadingAt > 4000) {
                stopMeasurement();
                setStatus("NO SENSOR DATA", "Sensor data interrupted. Retrying automatically.", RED);
                handler.postDelayed(retry, 2000); return;
            }
            handler.postDelayed(this, 1000);
        }
    };
    @Override public void onSensorChanged(SensorEvent e) {
        if (!foreground || !requested || !measuring || e.sensor.getType() != Sensor.TYPE_MAGNETIC_FIELD || e.values.length < 3) return;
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
        if (alarmLatch.observe(monitor.isCalibrated() && monitor.isAlert())) {
            // Preserve the confirmed event on screen. No more sensor readings or
            // automatic retries may clear this latch or re-trigger the alarm.
            haltSensor();
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setStatus("ALARM ACTIVE", "Magnetic change detected. Press END / STOP to silence and reset.", RED);
            if (!soundLoop) { soundLoop = true; handler.post(pulse); }
            return;
        }
        if (!monitor.isCalibrated()) {
            if (monitor.isUnstable()) setStatus("UNSTABLE FIELD", "Waiting for stable readings. Automatic calibration is retrying.", DEEP);
            else setStatus("CALIBRATING…", "Automatic setup. Start away from nearby phones and metal.", DEEP);
        } else if (monitor.wasRebased()) {
            setStatus("SCANNING", "Baseline updated automatically. Existing objects remain unknown.", GREEN);
        } else {
            setStatus("SCANNING", "Monitoring magnetic-field changes automatically.", GREEN);
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (requested && measuring && sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD && accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            accurate = false;
            monitor.reset(); stopAudio(); fieldValue.setText("— µT");
            diagnostic.setText("Change — µT  ·  Auto threshold — µT");
            setStatus("UNRELIABLE SENSOR", "Waiting for a reliable sensor reading. No reliable detection is available.", RED);
        }
    }
    private boolean alarmEligible() {
        return foreground && requested && alarmLatch.isLatched();
    }
    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            if (!soundLoop || !alarmEligible()) {
                stopAudio(); return;
            }
            // Repeat finite pulses, with a short gap. There is no session timeout.
            // A finite individual tone prevents a stuck UI from leaving a tone on.
            if (tone != null) {
                try { toneFailed = !tone.startTone(ToneGenerator.TONE_DTMF_9, 450); }
                catch (RuntimeException ignored) { toneFailed = true; }
            }
            boolean muted = audioManager != null && audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
            audioNote.setText(tone == null || toneFailed ? "Alarm audio unavailable. Press END / STOP to reset."
                    : muted ? "Media volume muted. Raise volume to hear the alarm."
                    : "Alarm sounding · press END / STOP to silence");
            handler.postDelayed(this, 540);
        }
    };
    private void stopAudio() {
        soundLoop = false;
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
        // Never start or resume a scan without a new explicit START tap.
        updateControls();
        audioNote.setText("Alarm off until START");
    }
    @Override protected void onPause() {
        foreground = false;
        if (requested) endSession(); else stopMeasurement();
        if (tone != null) { tone.release(); tone = null; }
        super.onPause();
    }
    @Override protected void onDestroy() {
        foreground = false; requested = false; alarmLatch.stop(); stopMeasurement(); handler.removeCallbacksAndMessages(null);
        if (tone != null) { tone.release(); tone = null; }
        super.onDestroy();
    }
}
