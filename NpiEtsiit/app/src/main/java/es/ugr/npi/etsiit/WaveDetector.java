package es.ugr.npi.etsiit;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Detecta "pasar la mano" por encima del sensor de PROXIMIDAD del móvil:
 * el sensor pasa de lejos a cerca y vuelve a lejos en menos de un segundo.
 * En la guía paso a paso sirve para avanzar al siguiente paso sin tocar la pantalla.
 *
 * Muchos móviles tienen un sensor de proximidad binario (cerca/lejos), por eso el gesto
 * se define como la secuencia cerca -> lejos con una duración corta.
 */
public final class WaveDetector implements SensorEventListener {

    public interface Listener {
        void onWave();
    }

    /** Duración máxima de la secuencia cerca -> lejos para que cuente como gesto. */
    private static final long MAX_NEAR_MS = 1000;
    /** Tiempo mínimo entre dos gestos. */
    private static final long COOLDOWN_MS = 800;

    private final Listener listener;
    private SensorManager manager;
    private float maxRange;
    private boolean near;
    private long nearSince;
    private long lastWave;

    public WaveDetector(Listener listener) {
        this.listener = listener;
    }

    /** Empieza a escuchar. Devuelve false si el dispositivo no tiene sensor de proximidad. */
    public boolean start(SensorManager sensorManager) {
        Sensor proximity = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        if (proximity == null) {
            return false;
        }
        manager = sensorManager;
        maxRange = proximity.getMaximumRange();
        near = false;
        return sensorManager.registerListener(this, proximity, SensorManager.SENSOR_DELAY_NORMAL);
    }

    public void stop() {
        if (manager != null) {
            manager.unregisterListener(this);
            manager = null;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        long now = System.currentTimeMillis();
        boolean isNear = event.values[0] < maxRange;
        if (isNear && !near) {
            near = true;
            nearSince = now;
        } else if (!isNear && near) {
            near = false;
            if (now - nearSince < MAX_NEAR_MS && now - lastWave > COOLDOWN_MS) {
                lastWave = now;
                listener.onWave();
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
