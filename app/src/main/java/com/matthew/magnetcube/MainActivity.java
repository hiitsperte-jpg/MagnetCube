package com.matthew.magnetcube;

import android.app.Activity;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

public class MainActivity extends Activity {

    private SensorManager sensors;
    private MagnetSensorManager magnet;
    private PhysicsEngine physics;
    private CubeRenderer renderer;
    private GLSurfaceView glView;

    private TextView statusDot;
    private TextView statusText;
    private TextView sensorInfo;
    private TextView errorText;
    private TextView valueX, valueY, valueZ, valueMag, valueDelta;
    private Button btnToggle, btnCalibrate, btnReset;
    private SeekBar seekSensitivity, seekStrength;

    private boolean listening = false;
    private boolean live = false;

    private static final String SENSITIVITY_KEY = "sensitivity";
    private static final String STRENGTH_KEY = "strength";

    private static final int DOT_LIVE = 0xff34d399;

    private void setStatusDotColor(int color) {
        statusDot.getBackground().mutate().setTint(color);
        statusDot.invalidate();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        magnet = new MagnetSensorManager();
        physics = new PhysicsEngine();
        renderer = new CubeRenderer(physics);

        statusDot = findViewById(R.id.status_dot);
        statusText = findViewById(R.id.status_text);
        sensorInfo = findViewById(R.id.sensor_info);
        errorText = findViewById(R.id.error_text);
        valueX = findViewById(R.id.value_x);
        valueY = findViewById(R.id.value_y);
        valueZ = findViewById(R.id.value_z);
        valueMag = findViewById(R.id.value_mag);
        valueDelta = findViewById(R.id.value_delta);
        btnToggle = findViewById(R.id.btn_toggle);
        btnCalibrate = findViewById(R.id.btn_calibrate);
        btnReset = findViewById(R.id.btn_reset);
        seekSensitivity = findViewById(R.id.seek_sensitivity);
        seekStrength = findViewById(R.id.seek_strength);
        glView = findViewById(R.id.gl_view);

        glView.setEGLContextClientVersion(2);
        glView.setRenderer(renderer);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        physics.setSensitivity(seekSensitivity.getProgress() / 100f);
        physics.setAttraction(seekStrength.getProgress() / 100f);

        seekSensitivity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int value, boolean fromUser) {
                physics.setSensitivity(value / 100f);
            }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { }
        });

        seekStrength.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int value, boolean fromUser) {
                physics.setAttraction(value / 100f);
            }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { }
        });

        btnToggle.setOnClickListener(v -> toggleSensor());
        btnCalibrate.setOnClickListener(v -> {
            magnet.calibrate();
            Toast.makeText(this, R.string.status_ready, Toast.LENGTH_SHORT).show();
        });
        btnReset.setOnClickListener(v -> physics.resetCube());

        if (savedInstanceState != null) {
            seekSensitivity.setProgress(savedInstanceState.getInt(SENSITIVITY_KEY, 46));
            seekStrength.setProgress(savedInstanceState.getInt(STRENGTH_KEY, 46));
        }

        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        Sensor field = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        if (field == null) {
            errorText.setText(R.string.error_no_sensor);
            errorText.setVisibility(View.VISIBLE);
            statusText.setText(R.string.status_missing);
            btnToggle.setEnabled(false);
            btnCalibrate.setEnabled(false);
            sensorInfo.setText(R.string.no_sensor_info);
            Toast.makeText(this, R.string.no_sensor_info, Toast.LENGTH_LONG).show();
        }
    }

    private final SensorEventListener listener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            float x = event.values[0];
            float y = event.values[1];
            float z = event.values[2];
            float mag = (float) Math.sqrt(x * x + y * y + z * z);

            boolean ready = magnet.process(x, y, z);
            physics.setFieldDelta(magnet.getDeltaX(), magnet.getDeltaY(), magnet.getDeltaZ(),
                    magnet.getStrength(), ready);

            valueX.setText(String.format(Locale.US, "%.1f", x));
            valueY.setText(String.format(Locale.US, "%.1f", y));
            valueZ.setText(String.format(Locale.US, "%.1f", z));
            valueMag.setText(String.format(Locale.US, "%.1f", mag));
            valueDelta.setText(String.format(Locale.US,
                    "\u0394 from baseline: %.1f, %.1f, %.1f \u00b5T",
                    magnet.getDeltaX(), magnet.getDeltaY(), magnet.getDeltaZ()));
            sensorInfo.setText(String.format(Locale.US,
                    "field: %s\n|B|: %.1f \u00b5T\ndelta: %.1f\n", magnet.getStrengthText(), mag,
                    (float) Math.sqrt(magnet.getDeltaX() * magnet.getDeltaX()
                            + magnet.getDeltaY() * magnet.getDeltaY()
                            + magnet.getDeltaZ() * magnet.getDeltaZ())));

            if (ready && !live) {
                live = true;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setStatusDotColor(DOT_LIVE);
                        statusText.setText(R.string.status_live);
                    }
                });
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private void toggleSensor() {
        Sensor field = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        if (field == null) {
            Toast.makeText(this, R.string.no_sensor_info, Toast.LENGTH_SHORT).show();
            return;
        }
        if (listening) {
            sensors.unregisterListener(listener);
            listening = false;
            live = false;
            statusText.setText(R.string.status_paused);
            btnToggle.setText(R.string.start_sensor);
        } else {
            if (sensors.registerListener(listener, field, SensorManager.SENSOR_DELAY_UI)) {
                listening = true;
                magnet.calibrate();
                statusText.setText(R.string.status_ready);
                btnToggle.setText(R.string.stop_sensor);
            } else {
                statusText.setText(R.string.status_start_failed);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        glView.onResume();
    }

    @Override
    protected void onPause() {
        glView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (listening) {
            sensors.unregisterListener(listener);
            listening = false;
            live = false;
            statusText.setText(R.string.status_paused);
            btnToggle.setText(R.string.start_sensor);
        }
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(SENSITIVITY_KEY, seekSensitivity.getProgress());
        outState.putInt(STRENGTH_KEY, seekStrength.getProgress());
    }
}
