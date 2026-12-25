# NVU Metal Sensor Auto 3.0

Native Android offline prototype with automatic field-change monitoring and the supplied NVU logo. This is a magnetic field detector, not an RF receiver or phone classifier. Read START_HERE_AR.txt for updating the current GitHub repository (the root app/ project, not the obsolete android/ launcher).

## Automatic behavior
- Opens directly into monitoring; no Start, sensitivity slider or manual calibration controls.
- Starts a fresh 2-second calibration on foreground entry and automatic retry after interrupted readings. Rejects unstable calibration. At least 12 samples are needed.
- Computes the vector magnitude. Initial threshold adapts to ambient calibration noise using clamp(6σ + 2, 5, 18) μT. Limits are experimental design values, not validated detection limits.
- Fixed baseline for the monitoring session avoids absorbing an approaching or stationary disturbance into the baseline. Smoothed deviation must persist 140 ms to trigger, and return below 60% of threshold for 300 ms to clear.
- Loud repeated 400 ms ToneGenerator DTMF pulses every 500 ms at maximum application volume on STREAM_MUSIC. Actual audible level and routing depend on device/system volume and policy; no system volume override.
- Stops sound on dismissal/background, loss of readings, invalid or unreliable readings. Automatic recovery from interruptions; sensor unavailable shown explicitly.
- No camera, microphone, Bluetooth, network permission or data storage.

## Validation
Pure Java synthetic tests compiled and passed using the available JVM (automatic calibration, adaptive threshold, sustained positive/negative change, release, baseline stability, unstable calibration, invalid values, spike and stale-data recovery).
Android APK compilation and real-phone sensor/audio tests were not performed in this environment (no Android SDK). Build online with GitHub Actions (bundled workflow supports fresh repository, existing root workflow can also build app/). Install and test the new version on actual hardware before relying on it.

This is not a guaranteed phone detector. A magnetometer measures magnetic-field magnitude, cannot identify a device or its RF frequencies, and can miss phones or respond to other magnetic sources. A phone present during calibration can be absorbed into the ambient baseline. Not a certified security scanner.
