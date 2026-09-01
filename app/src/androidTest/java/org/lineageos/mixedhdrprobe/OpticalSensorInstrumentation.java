/*
 * Copyright 2026 Mixed HDR Probe contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.lineageos.mixedhdrprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Headless sensor recorder for repeatable low-brightness optical-proxy tests.
 *
 * <p>The instrumentation process remains alive while the probe activity enters
 * and exits PiP, so sensor events can be collected on both sides of layer
 * removal without adding another visible surface.</p>
 */
public final class OpticalSensorInstrumentation extends Instrumentation
        implements SensorEventListener {
    private static final String TAG = "MixedHdrOptical";
    private static final String COLOR_SENSOR = "com.google.sensor.color";
    private static final String COMBO_LIGHT_SENSOR = "com.google.sensor.combo_light";
    private static final String FRONT_CAMERA_LIGHT_SENSOR =
            "com.google.sensor.front_camera_light";

    private final List<Sensor> mSensors = new ArrayList<>();
    private Bundle mArguments;
    private SensorManager mSensorManager;
    private long mSampleCount;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        mArguments = arguments;
        start();
    }

    @Override
    public void onStart() {
        super.onStart();
        Bundle arguments = mArguments;
        String scenario = arguments == null ? null : arguments.getString("scenario");
        if (scenario == null || scenario.isEmpty()) {
            scenario = "idle";
        }
        long durationMs = parseLong(arguments, "duration_ms", 4000L);
        long preExitMs = parseLong(arguments, "pre_exit_ms", 7000L);
        long postExitMs = parseLong(arguments, "post_exit_ms", 2500L);

        try {
            registerOpticalSensors();
            Log.i(TAG, "MARKER start scenario=" + scenario
                    + " elapsedNs=" + SystemClock.elapsedRealtimeNanos());
            if (scenario.startsWith("optical_")) {
                Activity activity = startProbe(scenario, false);
                SystemClock.sleep(durationMs);
                finishActivity(activity);
            } else if ("pip_exit".equals(scenario)) {
                Activity activity = startProbe("video", true);
                SystemClock.sleep(preExitMs);
                Log.i(TAG, "MARKER pip_exit_begin elapsedNs="
                        + SystemClock.elapsedRealtimeNanos());
                finishActivity(activity);
                SystemClock.sleep(postExitMs);
                Log.i(TAG, "MARKER pip_exit_end elapsedNs="
                        + SystemClock.elapsedRealtimeNanos());
            } else {
                SystemClock.sleep(durationMs);
            }
            Bundle result = new Bundle();
            result.putLong("samples", mSampleCount);
            result.putString("scenario", scenario);
            finish(Activity.RESULT_OK, result);
        } catch (RuntimeException e) {
            Log.e(TAG, "FAIL scenario=" + scenario, e);
            Bundle result = new Bundle();
            result.putString("error", e.toString());
            finish(Activity.RESULT_CANCELED, result);
        } finally {
            if (mSensorManager != null) {
                mSensorManager.unregisterListener(this);
            }
        }
    }

    private Activity startProbe(String mode, boolean autoPip) {
        Intent intent = new Intent(getTargetContext(), MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        intent.putExtra("mode", mode);
        intent.putExtra("auto_pip", autoPip);
        return startActivitySync(intent);
    }

    private void finishActivity(Activity activity) {
        runOnMainSync(activity::finishAndRemoveTask);
        waitForIdleSync();
    }

    private void registerOpticalSensors() {
        mSensorManager = (SensorManager) getTargetContext()
                .getSystemService(Context.SENSOR_SERVICE);
        if (mSensorManager == null) {
            throw new IllegalStateException("SensorManager unavailable");
        }
        for (Sensor sensor : mSensorManager.getSensorList(Sensor.TYPE_ALL)) {
            String stringType = sensor.getStringType();
            if (sensor.getType() == Sensor.TYPE_LIGHT
                    || COLOR_SENSOR.equals(stringType)
                    || COMBO_LIGHT_SENSOR.equals(stringType)
                    || FRONT_CAMERA_LIGHT_SENSOR.equals(stringType)) {
                if (mSensorManager.registerListener(
                        this, sensor, SensorManager.SENSOR_DELAY_FASTEST)) {
                    mSensors.add(sensor);
                    Log.i(TAG, "SENSOR registered name=" + sensor.getName()
                            + " type=" + stringType
                            + " minDelayUs=" + sensor.getMinDelay());
                }
            }
        }
        if (mSensors.isEmpty()) {
            throw new IllegalStateException("no optical sensors registered");
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        mSampleCount++;
        StringBuilder values = new StringBuilder();
        for (int i = 0; i < event.values.length; i++) {
            if (i > 0) {
                values.append(',');
            }
            values.append(String.format(Locale.US, "%.6f", event.values[i]));
        }
        Log.i(TAG, "SAMPLE sensorNs=" + event.timestamp
                + " elapsedNs=" + SystemClock.elapsedRealtimeNanos()
                + " type=" + event.sensor.getStringType()
                + " values=" + values);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        Log.i(TAG, "ACCURACY type=" + sensor.getStringType() + " value=" + accuracy);
    }

    private static long parseLong(Bundle arguments, String key, long defaultValue) {
        if (arguments == null) {
            return defaultValue;
        }
        String value = arguments.getString(key);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
