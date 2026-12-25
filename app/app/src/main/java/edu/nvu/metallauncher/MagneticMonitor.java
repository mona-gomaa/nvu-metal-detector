package edu.nvu.metallauncher;

/**
 * Automatic magnetic-field change detector.
 * Magnitudes and thresholds are microtesla, not radio frequencies.
 * The noise estimate selects a threshold; this is not a phone classifier.
 */
public final class MagneticMonitor {
    private static final long CALIBRATION_MS = 2000;
    private static final int MIN_SAMPLES = 12;
    private static final double MAX_SPREAD = 8.0;
    private static final double MIN_THRESHOLD = 5.0;
    private static final double MAX_THRESHOLD = 18.0;
    private static final double ALPHA = 0.38;
    private static final long TRIGGER_MS = 140;
    private static final long CLEAR_MS = 300;
    private static final double CLEAR_RATIO = 0.60;
    private double baseline, field, deviation, threshold, mean, m2, min, max;
    private int count;
    private long start, lastTime, highSince, lowSince;
    private boolean calibrated, alert;

    public MagneticMonitor() { reset(); }

    public void reset() {
        calibrated = alert = false;
        count = 0;
        baseline = deviation = mean = m2 = 0;
        field = Double.NaN;
        threshold = MIN_THRESHOLD;
        min = Double.POSITIVE_INFINITY;
        max = Double.NEGATIVE_INFINITY;
        start = lastTime = highSince = lowSince = -1;
    }

    public boolean sample(double x, double y, double z, long now) {
        double magnitude = Math.hypot(Math.hypot(x, y), z);
        if (Double.isNaN(magnitude) || Double.isInfinite(magnitude)) return false;
        if (lastTime >= 0 && (now < lastTime || now - lastTime > 2000)) reset();
        lastTime = now;
        if (!calibrated) {
            if (start < 0) start = now;
            min = Math.min(min, magnitude);
            max = Math.max(max, magnitude);
            ++count;
            double d = magnitude - mean;
            mean += d / count;
            m2 += d * (magnitude - mean);
            field = magnitude;
            if (now - start >= CALIBRATION_MS && count >= MIN_SAMPLES) {
                if (max - min > MAX_SPREAD) {
                    // Wait for a stable ambient field without operator controls.
                    reset();
                    start = lastTime = now;
                    count = 1;
                    mean = min = max = field = magnitude;
                } else {
                    baseline = field = mean;
                    double noise = Math.sqrt(Math.max(0, m2 / (count - 1)));
                    threshold = Math.max(MIN_THRESHOLD, Math.min(MAX_THRESHOLD, 6 * noise + 2));
                    calibrated = true;
                }
            }
            return true;
        }
        field += ALPHA * (magnitude - field);
        deviation = Math.abs(field - baseline);

        // Keep the baseline and threshold fixed for the current session: a slow
        // approach must not be silently learned as ambient, and an active alert
        // must not recalibrate. A new foreground session recalibrates.
        if (!alert) {
            lowSince = -1;
            if (deviation >= threshold) {
                if (highSince < 0) highSince = now;
                if (now - highSince >= TRIGGER_MS) alert = true;
            } else highSince = -1;
        } else {
            highSince = -1;
            if (deviation <= threshold * CLEAR_RATIO) {
                if (lowSince < 0) lowSince = now;
                if (now - lowSince >= CLEAR_MS) { alert = false; lowSince = -1; }
            } else lowSince = -1;
        }
        return true;
    }

    public boolean isCalibrated() { return calibrated; }
    public boolean isAlert() { return alert; }
    public double field() { return field; }
    public double baseline() { return baseline; }
    public double deviation() { return deviation; }
    public double threshold() { return threshold; }
}
