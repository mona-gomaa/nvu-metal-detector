package edu.nvu.metallauncher;

/**
 * Automatic magnetic-field event detector, not a phone or RF classifier.
 * All measurements are in microtesla. Thresholds are experimental.
 */
public final class MagneticMonitor {
    private static final long CALIBRATION_MS = 1600;
    private static final int MIN_SAMPLES = 10;
    private static final double MAX_SPREAD = 7.0;
    private static final double MIN_THRESHOLD = 2.5;
    private static final double MAX_THRESHOLD = 14.0;
    private static final double ALPHA = 0.55;
    private static final long TRIGGER_MS = 100, CLEAR_MS = 250;
    private static final double CLEAR_RATIO = 0.55;
    private static final long PERSISTENT_MS = 12000, STABLE_MS = 2500;
    private double baseline, field, deviation, threshold, mean, m2, min, max;
    private double plateauMean, plateauMin, plateauMax;
    private int count, plateauCount;
    private long start, lastTime, highSince, lowSince, alertSince, plateauSince;
    private long sequence, eventId;
    private boolean calibrated, alert, rebased, unstable;

    public MagneticMonitor() { reset(); }

    public void reset() {
        calibrated = alert = rebased = unstable = false;
        count = 0;
        baseline = deviation = mean = m2 = 0;
        field = Double.NaN;
        threshold = MIN_THRESHOLD;
        min = Double.POSITIVE_INFINITY;
        max = Double.NEGATIVE_INFINITY;
        start = lastTime = highSince = lowSince = alertSince = -1;
        eventId = 0; // sequence remains monotonic across resets
        clearPlateau();
    }

    private void clearPlateau() {
        plateauSince = -1; plateauCount = 0; plateauMean = 0;
        plateauMin = Double.POSITIVE_INFINITY;
        plateauMax = Double.NEGATIVE_INFINITY;
    }

    private void addPlateau(double value, long now) {
        if (plateauSince < 0) plateauSince = now;
        double limit = Math.max(1.2, 0.35 * threshold);
        double a = Math.min(plateauMin, value), b = Math.max(plateauMax, value);
        if (b - a > limit) { clearPlateau(); plateauSince = now; }
        plateauMin = Math.min(plateauMin, value);
        plateauMax = Math.max(plateauMax, value);
        plateauCount++;
        plateauMean += (value - plateauMean) / plateauCount;
    }

    public boolean sample(double x, double y, double z, long now) {
        double magnitude = Math.hypot(Math.hypot(x, y), z);
        if (Double.isNaN(magnitude) || Double.isInfinite(magnitude)) return false;
        if (lastTime >= 0 && (now < lastTime || now - lastTime > 2000)) reset();
        lastTime = now;
        if (!calibrated) {
            if (start < 0) start = now;
            min = Math.min(min, magnitude); max = Math.max(max, magnitude);
            ++count;
            double d = magnitude - mean;
            mean += d / count; m2 += d * (magnitude - mean);
            field = magnitude;
            if (now - start >= CALIBRATION_MS && count >= MIN_SAMPLES) {
                if (max - min > MAX_SPREAD) {
                    reset();
                    unstable = true;
                    start = lastTime = now; count = 1;
                    mean = min = max = field = magnitude;
                } else {
                    baseline = field = mean;
                    double noise = Math.sqrt(Math.max(0, m2 / Math.max(1,count - 1)));
                    threshold = Math.max(MIN_THRESHOLD, Math.min(MAX_THRESHOLD, 5 * noise + 1.5));
                    calibrated = true; unstable = false;
                }
            }
            return true;
        }
        field += ALPHA * (magnitude - field);
        deviation = Math.abs(field - baseline);
        if (!alert) {
            lowSince = -1;
            if (deviation >= threshold) {
                if (highSince < 0) highSince = now;
                if (now - highSince >= TRIGGER_MS) {
                    alert = true; eventId = ++sequence; alertSince = now; clearPlateau();
                }
            } else highSince = -1;
        } else {
            highSince = -1;
            if (deviation <= threshold * CLEAR_RATIO) {
                clearPlateau();
                if (lowSince < 0) lowSince = now;
                if (now - lowSince >= CLEAR_MS) {
                    alert = false; eventId = 0; lowSince = -1; alertSince = -1;
                }
            } else {
                lowSince = -1;
                addPlateau(magnitude, now);
                // Long stable offsets can result from moving to a new environment.
                // Recenter only when stable; the existing source is still UNKNOWN.
                // This can absorb a real stationary phone and cannot certify absence.
                if (now - alertSince >= PERSISTENT_MS && plateauCount >= MIN_SAMPLES
                        && now - plateauSince >= STABLE_MS) {
                    baseline = field = plateauMean;
                    deviation = 0;
                    alert = false; eventId = 0; lowSince = -1; alertSince = -1;
                    rebased = true; clearPlateau();
                }
            }
        }
        return true;
    }
    public boolean isCalibrated() { return calibrated; }
    public boolean isUnstable() { return unstable; }
    public boolean isAlert() { return alert; }
    public boolean wasRebased() { return rebased; }
    public long eventId() { return eventId; }
    public double field() { return field; }
    public double baseline() { return baseline; }
    public double deviation() { return deviation; }
    public double threshold() { return threshold; }

    /**
     * Manual acknowledgement alarm: once a confirmed event occurs during
     * an armed session, it stays latched regardless of later sensor values.
     * END, or lifecycle shutdown, explicitly disarms the session.
     */
    public static final class AlarmLatch {
        private boolean armed, latched;
        public void start() { armed = true; latched = false; }
        public boolean observe(boolean confirmed) {
            if (armed && confirmed) latched = true;
            return armed && latched;
        }
        public boolean isLatched() { return armed && latched; }
        public void stop() { armed = false; latched = false; }
    }
}
