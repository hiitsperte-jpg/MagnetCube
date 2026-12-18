# Magnet Cube

A real native Android app: a 3D cube in an OpenGL ES 2.0 scene reacts to your
phone's actual magnetometer (Sensor.TYPE_MAGNETIC_FIELD). No simulated data,
no WebView, no AndroidX, no third-party libraries, no permissions, no internet.

Package: com.matthew.magnetcube | minSdk 26 | targetSdk 34 | Java (no lambdas)

## What it does

- Reads the live X/Y/Z magnetic field in microtesla from the hardware sensor.
- Shows |B| and the change from an ambient baseline (auto-set on the first
  reading; re-set any time with Calibrate).
- Drives a virtual magnet in the 3D scene from the field delta. The field
  measures direction/strength at the phone, not a magnet's position or
  distance, so the magnet follows the field's pull, not a real position.
- The cube is pulled toward the magnet with acceleration, inertia, damping,
  and it bounces off the visible collision boundary box.
- Start/Stop sensor, Calibrate baseline, Reset cube, sensitivity and
  attraction sliders.
- If the device has no magnetometer it says so clearly and fakes nothing.

## Project layout

    app/src/main/java/com/matthew/magnetcube/
      MainActivity.java        UI, lifecycle, wiring only
      MagnetSensorManager.java hardware sensor, smoothing, baseline
      PhysicsEngine.java       frame-time physics (magnet spring + cube attraction)
      CubeRenderer.java        OpenGL ES 2.0 shaders and draw calls
    app/src/main/res/          layout, drawables, strings, colors, theme
    app/src/main/AndroidManifest.xml
    app/build.gradle, build.gradle, settings.gradle, gradle.properties

## Build

```bash
gradle assembleDebug        # or gradle wrapper --gradle-version 8.0 first
```

APK lands at `app/build/outputs/apk/debug/app-debug.apk`.

Sensor data is only read while the app is in the foreground; the listener is
unregistered in onPause/onStop and the GL surface is paused with it.

## Releases

Push a commit to `main` whose message contains `[release]` and CI builds the debug APK, packages a source zip and publishes both to a GitHub release.

MIT License, (c) 2026 Matthew.
