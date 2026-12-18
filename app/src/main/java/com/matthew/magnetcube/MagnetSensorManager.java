package com.matthew.magnetcube;

/** Reads the phone's real magnetometer: smoothing, ambient baseline and field delta. */
public class MagnetSensorManager {

    private static final float SMOOTH = 0.15f; // EMA factor: 0..1, higher = jumpier

    private final float[] smoothed = new float[3];
    private final float[] baseline = new float[3];
    private boolean haveReading = false;
    private boolean haveBaseline = false;
    private float strength;

    private float deltaX, deltaY, deltaZ;

    /** Feed one raw reading (in uT). Returns true once the baseline is set. */
    public boolean process(float x, float y, float z) {
        if (!haveReading) {
            smoothed[0] = x;
            smoothed[1] = y;
            smoothed[2] = z;
            haveReading = true;
        } else {
            smoothed[0] += SMOOTH * (x - smoothed[0]);
            smoothed[1] += SMOOTH * (y - smoothed[1]);
            smoothed[2] += SMOOTH * (z - smoothed[2]);
        }
        strength = (float) Math.sqrt(
                smoothed[0] * smoothed[0]
                        + smoothed[1] * smoothed[1]
                        + smoothed[2] * smoothed[2]);
        if (!haveBaseline) {
            baseline[0] = smoothed[0];
            baseline[1] = smoothed[1];
            baseline[2] = smoothed[2];
            haveBaseline = true;
        }
        deltaX = smoothed[0] - baseline[0];
        deltaY = smoothed[1] - baseline[1];
        deltaZ = smoothed[2] - baseline[2];
        return true;
    }

    /** Re-zero the ambient-field baseline. */
    public void calibrate() {
        if (haveReading) {
            baseline[0] = smoothed[0];
            baseline[1] = smoothed[1];
            baseline[2] = smoothed[2];
            deltaX = deltaY = deltaZ = 0f;
        }
    }

    public float getDeltaX() { return deltaX; }
    public float getDeltaY() { return deltaY; }
    public float getDeltaZ() { return deltaZ; }
    public float getStrength() { return strength; }

    public String getStrengthText() {
        if (strength < 30f) return "weak";
        if (strength < 45f) return "normal";
        if (strength < 70f) return "strong";
        return "very strong";
    }
}
