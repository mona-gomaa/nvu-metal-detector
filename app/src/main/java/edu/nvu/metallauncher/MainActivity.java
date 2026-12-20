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
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

/** Independent NVU magnetic-field experiment. No other app, network, or third-party code is required. */
public class MainActivity extends Activity implements SensorEventListener {
    private static final int NAVY = Color.rgb(1, 76, 116);
    private static final int DEEP = Color.rgb(1, 52, 82);
    private static final int ORANGE = Color.rgb(227, 123, 49);
    private static final int LIGHT = Color.rgb(248, 250, 253);
    private static final int MUTED = Color.rgb(83, 101, 120);
    private static final int GREEN = Color.rgb(17, 111, 83);
    private static final int RED = Color.rgb(185, 49, 44);
    private static final int WHITE = Color.WHITE;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MagneticMonitor monitor = new MagneticMonitor();
    private SensorManager sensorManager;
    private Sensor magnetometer;
    private boolean detectorScreen, measuring, soundEnabled = true, soundLoop, testingSound, accurate = true;
    private double threshold = 20;
    private long lastReadingAt;
    private ToneGenerator tone;
    private TextView status, fieldValue, baselineValue, deltaValue, sensitivityValue, statusDetail, audioNote;
    private Button measureButton, calibrateButton, soundButton;
    private ProgressBar bar;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        magnetometer = sensorManager == null ? null : sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        try { tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 100); }
        catch (RuntimeException ignored) { tone = null; }
        getWindow().setStatusBarColor(LIGHT);
        getWindow().setNavigationBarColor(LIGHT);
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        showWelcome();
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setGravity(Gravity.CENTER); t.setLineSpacing(dp(2), 1f); return t;
    }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL); return l;
    }
    private void add(LinearLayout parent, View v, int height, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, height < 0 ? height : dp(height));
        lp.topMargin = dp(top); parent.addView(v, lp);
    }
    private Button button(String caption, int bg, int fg) {
        Button b = new Button(this); b.setText(caption); b.setAllCaps(false);
        b.setTextColor(fg); b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextSize(15); b.setBackground(rounded(bg, 13)); b.setMinHeight(dp(48));
        return b;
    }
    private void setPage(LinearLayout content) {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(LIGHT);
        content.setPadding(dp(20), dp(20), dp(20), dp(24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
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
    private void addBrand(LinearLayout parent, boolean compact) {
        ImageView logo = new ImageView(this); logo.setImageResource(R.drawable.nvu_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("Nile Valley University logo");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(compact ? 54 : 100), dp(compact ? 67 : 126));
        lp.bottomMargin = dp(10); parent.addView(logo, lp);
        add(parent, text("Nile Valley University", compact ? 17 : 22, DEEP, true), -2, 0);
        if (!compact) add(parent, text("Faculty of Computers and Artificial Intelligence", 13, MUTED, false), -2, 4);
    }
    private void showWelcome() {
        stopMeasurement(); detectorScreen = false;
        LinearLayout root = column(); root.setGravity(Gravity.CENTER);
        addBrand(root, false);
        LinearLayout card = column(); card.setPadding(dp(20), dp(24), dp(20), dp(22)); card.setBackground(rounded(NAVY, 24));
        add(card, text("Welcome", 13, Color.rgb(210, 231, 246), true), -2, 0);
        add(card, text("Metal Detector", 33, WHITE, true), -2, 8);
        add(card, text("Measure nearby magnetic field changes using your phone's sensor.", 15, WHITE, false), -2, 12);
        Button start = button("START DETECTION", ORANGE, DEEP);
        start.setOnClickListener(v -> showDetector()); add(card, start, 54, 22);
        add(card, text(magnetometer == null ? "Magnetic sensor not available on this device." : "Built in • Works offline", 13, WHITE, false), -2, 12);
        add(root, card, -2, 24);
        add(root, text("Independent magnetic-field prototype. Does not require or include the Smart Tools co. application.", 12, MUTED, false), -2, 18);
        add(root, text("Not a certified security detector. A quiet reading does not establish that metal is absent.", 12, MUTED, false), -2, 8);
        setPage(root);
    }
    private void showDetector() {
        detectorScreen = true;
        LinearLayout root = column();
        addBrand(root, true);
        LinearLayout card = column(); card.setPadding(dp(18), dp(20), dp(18), dp(20)); card.setBackground(rounded(NAVY, 22));
        add(card, text("MAGNETIC FIELD", 13, Color.rgb(210, 231, 246), true), -2, 0);
        fieldValue = text("— µT", 46, WHITE, true); add(card, fieldValue, -2, 6);
        status = text("Ready", 19, WHITE, true); add(card, status, -2, 10);
        status.setPadding(dp(9), dp(10), dp(9), dp(10)); status.setBackground(rounded(DEEP, 12));
        statusDetail = text("Keep the phone away from magnets and iron during calibration.", 13, WHITE, false); add(card, statusDetail, -2, 10);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(1000);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(ORANGE)); add(card, bar, 9, 15);
        add(root, card, -2, 20);
        LinearLayout readouts = new LinearLayout(this); readouts.setOrientation(LinearLayout.HORIZONTAL);
        baselineValue = text("Baseline\n— µT", 15, DEEP, true);
        deltaValue = text("Change\n— µT", 15, DEEP, true);
        for (TextView v : new TextView[]{baselineValue, deltaValue}) {
            v.setPadding(dp(6), dp(14), dp(6), dp(14)); v.setBackground(rounded(WHITE, 13));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(3), 0, dp(3), 0); readouts.addView(v, lp);
        }
        add(root, readouts, -2, 12);
        sensitivityValue = text("", 15, DEEP, true); sensitivityValue.setText("Alert threshold: " + (int) threshold + " µT");
        add(root, sensitivityValue, -2, 16);
        SeekBar sensitivity = new SeekBar(this); sensitivity.setMax(45); sensitivity.setProgress((int) threshold - 5);
        sensitivity.setContentDescription("Adjust magnetic field change alert threshold");
        sensitivity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int value, boolean fromUser) {
                threshold = value + 5; sensitivityValue.setText("Alert threshold: " + (int) threshold + " µT");
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        add(root, sensitivity, 44, 1);
        measureButton = button("Start measuring", ORANGE, DEEP);
        measureButton.setOnClickListener(v -> { if (measuring) stopMeasurement(); else startMeasurement(); });
        add(root, measureButton, 52, 8);
        calibrateButton = button("Recalibrate baseline", NAVY, WHITE);
        calibrateButton.setOnClickListener(v -> { if (measuring) resetCalibration(); }); add(root, calibrateButton, 48, 8);
        LinearLayout soundRow = new LinearLayout(this); soundRow.setOrientation(LinearLayout.HORIZONTAL);
        soundButton = button(soundEnabled ? "Mute alarm" : "Enable alarm", DEEP, WHITE);
        soundButton.setOnClickListener(v -> {
            soundEnabled = !soundEnabled; soundButton.setText(soundEnabled ? "Mute alarm" : "Enable alarm");
            if (!soundEnabled) stopAudio(); else updateAlarm();
        });
        Button test = button("Test sound", DEEP, WHITE); test.setOnClickListener(v -> testAudio());
        for (Button b : new Button[]{soundButton, test}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
            lp.setMargins(dp(3), 0, dp(3), 0); soundRow.addView(b, lp);
        }
        add(root, soundRow, -2, 8);
        audioNote = text(tone == null ? "Sound unavailable on this device." : "Alarm uses media volume.", 12, MUTED, false);
        add(root, audioNote, -2, 5);
        Button back = button("Back to welcome", Color.rgb(225, 235, 244), DEEP);
        back.setOnClickListener(v -> showWelcome()); add(root, back, 48, 12);
        add(root, text("The sensor measures magnetic field changes, not metal identity. Nearby electronics, magnets and phone motion can affect readings. It may miss non-magnetic metals.", 12, MUTED, false), -2, 14);
        setPage(root);
        startMeasurement();
    }

    private void setStatus(String label, String detail, int color) {
        if (status == null) return;
        status.setText(label); status.setBackground(rounded(color, 12)); statusDetail.setText(detail);
    }
    private void clearValues() {
        if (fieldValue == null) return;
        fieldValue.setText("— µT"); baselineValue.setText("Baseline\n— µT"); deltaValue.setText("Change\n— µT");
        bar.setProgress(0);
    }
    private void resetCalibration() {
        monitor.reset(); stopAudio(); clearValues();
        setStatus("Calibrating…", "Hold the phone still, away from metal and magnets, for at least 2 seconds.", DEEP);
    }
    private void startMeasurement() {
        if (magnetometer == null || sensorManager == null) {
            clearValues(); setStatus("Sensor unavailable", "This phone does not have a supported magnetometer.", RED);
            measureButton.setEnabled(false); calibrateButton.setEnabled(false); return;
        }
        if (measuring) return;
        accurate = true; resetCalibration(); measuring = true;
        lastReadingAt = SystemClock.elapsedRealtime();
        boolean registered;
        try { registered = sensorManager.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI); }
        catch (RuntimeException ex) { registered = false; }
        if (!registered) {
            measuring = false; setStatus("Sensor unavailable", "Android could not activate the magnetic field sensor.", RED);
            measureButton.setText("Retry"); calibrateButton.setEnabled(false); return;
        }
        measureButton.setText("Stop measuring"); calibrateButton.setEnabled(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        handler.removeCallbacks(watchdog); handler.postDelayed(watchdog, 1000);
    }
    private void stopMeasurement() {
        measuring = false; if (sensorManager != null) sensorManager.unregisterListener(this);
        monitor.reset(); handler.removeCallbacks(watchdog); stopAudio();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (detectorScreen && measureButton != null) {
            measureButton.setText("Start measuring"); calibrateButton.setEnabled(false);
            clearValues(); setStatus("Stopped", "Press Start measuring to calibrate again.", DEEP);
        }
    }
    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (!measuring) return;
            if (SystemClock.elapsedRealtime() - lastReadingAt > 4000) {
                stopMeasurement(); setStatus("No sensor data", "Press Start measuring to retry.", RED); return;
            }
            handler.postDelayed(this, 1000);
        }
    };
    @Override public void onSensorChanged(SensorEvent e) {
        if (!measuring || e.sensor.getType() != Sensor.TYPE_MAGNETIC_FIELD || e.values.length < 3) return;
        long now = SystemClock.elapsedRealtime();
        if (now - lastReadingAt > 2000) resetCalibration();
        lastReadingAt = now;
        boolean goodAccuracy = e.accuracy != SensorManager.SENSOR_STATUS_UNRELIABLE;
        if (!goodAccuracy) {
            if (accurate) { monitor.reset(); stopAudio(); clearValues(); }
            accurate = false;
            setStatus("Low sensor accuracy", "Move away from magnets; calibrate your phone's compass, then hold still.", RED);
            return;
        }
        if (!accurate) { accurate = true; resetCalibration(); }
        if (!monitor.sample(e.values[0], e.values[1], e.values[2], now, threshold)) {
            resetCalibration(); return;
        }
        fieldValue.setText(String.format(Locale.US, "%.1f µT", monitor.field()));
        if (!monitor.isCalibrated()) { updateAlarm(); return; }
        baselineValue.setText(String.format(Locale.US, "Baseline\n%.1f µT", monitor.baseline()));
        deltaValue.setText(String.format(Locale.US, "Change\n%.1f µT", monitor.deviation()));
        bar.setProgress((int) Math.min(1000, 1000 * monitor.deviation() / (2 * threshold)));
        if (monitor.isAlert()) setStatus("FIELD CHANGE DETECTED", "Magnetic change exceeded the threshold. Verify the reading.", RED);
        else setStatus("No strong field change", "Monitoring the current magnetic baseline.", GREEN);
        updateAlarm();
    }
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (measuring && sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD && accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            accurate = false; monitor.reset(); stopAudio(); clearValues();
            setStatus("Low sensor accuracy", "Move away from magnets and recalibrate the phone compass.", RED);
        }
    }
    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            if (!soundLoop || !measuring || !soundEnabled || !monitor.isAlert() || !accurate) {
                soundLoop = false; if (tone != null) tone.stopTone(); return;
            }
            if (tone != null) tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 190);
            handler.postDelayed(this, 600);
        }
    };
    private final Runnable endTest = () -> {
        testingSound = false; if (tone != null) tone.stopTone(); updateAlarm();
    };
    private void updateAlarm() {
        if (testingSound) return;
        if (measuring && accurate && monitor.isAlert() && soundEnabled && tone != null) {
            if (!soundLoop) { soundLoop = true; handler.post(pulse); }
        } else if (soundLoop) {
            soundLoop = false; handler.removeCallbacks(pulse); if (tone != null) tone.stopTone();
        }
    }
    private void stopAudio() {
        soundLoop = false; testingSound = false;
        handler.removeCallbacks(pulse); handler.removeCallbacks(endTest);
        if (tone != null) tone.stopTone();
    }
    private void testAudio() {
        if (tone == null) { audioNote.setText("Sound unavailable on this device."); return; }
        stopAudio(); testingSound = true;
        tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 280);
        handler.postDelayed(endTest, 350);
    }
    @Override protected void onPause() { super.onPause(); stopMeasurement(); }
    @Override public void onBackPressed() {
        if (detectorScreen) showWelcome(); else super.onBackPressed();
    }
    @Override protected void onDestroy() {
        stopMeasurement(); handler.removeCallbacksAndMessages(null);
        if (tone != null) { tone.release(); tone = null; }
        super.onDestroy();
    }
}
