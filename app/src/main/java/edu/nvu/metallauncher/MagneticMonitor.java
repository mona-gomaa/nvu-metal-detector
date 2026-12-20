package edu.nvu.metallauncher;

/** Pure Java field-change monitor. The values are magnetic magnitudes, not proof of metal. */
public final class MagneticMonitor {
    public static final long CALIBRATION_MS = 2000;
    private static final int MIN_SAMPLES = 12;
    private static final double MAX_SPREAD = 8.0;
    private static final double ALPHA = 0.30;
    private boolean calibrated, alert;
    private long start = -1;
    private int samples;
    private double sum, min, max, baseline, field, deviation;

    public void reset() {
        calibrated = false;
        alert = false;
        start = -1;
        samples = 0;
        sum = baseline = deviation = 0;
        field = Double.NaN;
        min = Double.POSITIVE_INFINITY;
        max = Double.NEGATIVE_INFINITY;
    }

    public MagneticMonitor() { reset(); }

    /** Returns false for an invalid sample. Threshold is an absolute deviation in microtesla. */
    public boolean sample(double x, double y, double z, long timeMs, double threshold) {
        double magnitude = Math.hypot(Math.hypot(x, y), z);
        if (Double.isNaN(magnitude) || Double.isInfinite(magnitude) || Double.isNaN(threshold) || Double.isInfinite(threshold) || threshold <= 0) return false;
        if (!calibrated) {
            if (start < 0 || timeMs < start) start = timeMs;
            field = magnitude;
            samples++;
            sum += magnitude;
            min = Math.min(min, magnitude);
            max = Math.max(max, magnitude);
            if (timeMs - start >= CALIBRATION_MS && samples >= MIN_SAMPLES) {
                if (max - min > MAX_SPREAD) {
                    // Keep the newest sample and await a stable ambient field.
                    reset();
                    start = timeMs;
                    samples = 1;
                    sum = min = max = field = magnitude;
                } else {
                    baseline = sum / samples;
                    field = baseline;
                    calibrated = true;
                }
            }
            return true;
        }
        field += ALPHA * (magnitude - field);
        deviation = Math.abs(field - baseline);
        // Hysteresis suppresses flicker near the chosen threshold.
        if (!alert && deviation >= threshold) alert = true;
        else if (alert && deviation <= threshold * 0.65) alert = false;
        return true;
    }

    public boolean isCalibrated() { return calibrated; }
    public boolean isAlert() { return alert; }
    public double field() { return field; }
    public double baseline() { return baseline; }
    public double deviation() { return deviation; }
}
