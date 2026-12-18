package com.matthew.magnetcube;

/** Frame-time physics for the magnet-cube chase. Pure Java, no engine. */
public class PhysicsEngine {

    public static final float BOUND = 1.6f;

    public final float[] cubePos = {0f, 0f, 0f};
    public float cubeSpinDeg = 0f;

    private final float[] cubeVel = {0f, 0f, 0f};

    public final float[] magnetPos = {0.8f, 0.5f, 0f};
    private final float[] magnetVel = {0f, 0f, 0f};

    private float sensitivity = 0.46f; // how hard the field delta drives the magnet
    private float attraction = 0.46f;  // how strongly the cube chases the magnet

    private static final float DAMP = 0.90f;          // cube velocity damping per frame
    private static final float MAGNET_DAMP = 0.86f;   // magnet velocity damping
    private static final float RETURN = 0.8f;         // spring pulling the magnet home
    private static final float SPIN = 55f;            // cube spin deg/sec
    private static final float EPS = 1e-6f;

    public void setSensitivity(float s) {
        sensitivity = Math.max(0.05f, Math.min(1f, s));
    }

    public void setAttraction(float a) {
        attraction = Math.max(0.05f, Math.min(1f, a));
    }

    public void resetCube() {
        cubePos[0] = cubePos[1] = cubePos[2] = 0f;
        cubeVel[0] = cubeVel[1] = cubeVel[2] = 0f;
    }

    /** Called from the sensor/UI thread; the field delta feeds the magnet, not the cube. */
    public void setFieldDelta(float dx, float dy, float dz, float strength, boolean ready) {
        synchronized (this) {
            if (!ready) {
                magnetVel[0] *= 0.9f;
                magnetVel[1] *= 0.9f;
                magnetVel[2] *= 0.9f;
                return;
            }
            float gain = sensitivity * 0.02f;
            magnetVel[0] += dx * gain;
            magnetVel[1] += dy * gain;
            magnetVel[2] += dz * gain * 0.5f; // phone tilt doubles the z feel, so halve it
            float map = 1.0f + Math.min(2.5f, strength / 25f);
            magnetVel[0] *= map * 0.5f + 0.5f;
            magnetVel[1] *= map * 0.5f + 0.5f;
            magnetVel[2] *= map * 0.5f + 0.5f;
        }
    }

    /** Step the physics by dt seconds. Called from the GL thread. */
    public void update(float dt) {
        synchronized (this) {
            float step = Math.min(dt, 0.05f);

            // Magnet: spring home + field kicks + damping.
            for (int i = 0; i < 3; i++) {
                magnetVel[i] -= magnetPos[i] * RETURN * step * 4f;
                magnetPos[i] += magnetVel[i] * step;
                magnetVel[i] *= (float) Math.pow(MAGNET_DAMP, step * 60f);
            }
            clampMagnet();

            // Cube: attraction toward the magnet + inertia + damping + bounce.
            for (int i = 0; i < 3; i++) {
                float dir = magnetPos[i] - cubePos[i];
                cubeVel[i] += dir * attraction * 4.5f * step;
                cubeVel[i] *= (float) Math.pow(DAMP, step * 60f);
                cubePos[i] += cubeVel[i] * step;
            }
            bounce();

            cubeSpinDeg += SPIN * step;
        }
    }

    private void clampMagnet() {
        float lim = BOUND * 0.95f;
        for (int i = 0; i < 3; i++) {
            if (magnetPos[i] > lim) {
                magnetPos[i] = lim;
                magnetVel[i] *= -0.4f;
            } else if (magnetPos[i] < -lim) {
                magnetPos[i] = -lim;
                magnetVel[i] *= -0.4f;
            }
        }
    }

    private void bounce() {
        float lim = BOUND - 0.35f; // cube half-size margin
        for (int i = 0; i < 3; i++) {
            if (cubePos[i] > lim) {
                cubePos[i] = lim;
                cubeVel[i] *= -0.55f;
            } else if (cubePos[i] < -lim) {
                cubePos[i] = -lim;
                cubeVel[i] *= -0.55f;
            }
        }
    }
}
