package es.ugr.npi.etsiit;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Inclinación del móvil, relativa a la postura en la que se sostenía al empezar (efecto "paralaje" del iPhone).
 * Usa el vector de rotación (giroscopio + acelerómetro fusionados); si no existe, el acelerómetro.
 * Entrega dos valores suavizados entre -1 y 1: x (inclinar a izquierda/derecha) e y (arriba/abajo).
 */
public final class TiltSensor implements SensorEventListener {

    public interface Listener {
        void onTilt(float x, float y);
    }

    /** Inclinación (radianes) que equivale a "a tope" (±1): unos 20 grados. */
    private static final float FULL_TILT = (float) Math.toRadians(20);
    /** Suavizado: cuánto pesa la medición nueva (más alto = más ágil, más tembloroso). */
    private static final float SMOOTHING = 0.18f;

    private final Listener listener;
    private SensorManager manager;
    private boolean useAccel;

    private final float[] matrix = new float[9];
    private final float[] baseMatrix = new float[9];
    private final float[] angles = new float[3];
    private boolean haveBase;
    private float baseAx, baseAy;
    private float x, y;

    public TiltSensor(Listener listener) {
        this.listener = listener;
    }

    /** Empieza a escuchar. Devuelve false si el móvil no tiene ningún sensor útil. */
    public boolean start(SensorManager sensorManager) {
        Sensor sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
        if (sensor == null) {
            sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }
        useAccel = false;
        if (sensor == null) {
            sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            useAccel = true;
        }
        if (sensor == null) {
            return false;
        }
        manager = sensorManager;
        haveBase = false;
        x = 0;
        y = 0;
        return sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
    }

    public void stop() {
        if (manager != null) {
            manager.unregisterListener(this);
            manager = null;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        float targetX;
        float targetY;
        if (useAccel) {
            float ax = event.values[0];
            float ay = event.values[1];
            if (!haveBase) {
                baseAx = ax;
                baseAy = ay;
                haveBase = true;
            }
            // Aceleración en m/s²: ~3,4 equivale a unos 20 grados de inclinación.
            targetX = -(ax - baseAx) / 3.4f;
            targetY = (ay - baseAy) / 3.4f;
        } else {
            SensorManager.getRotationMatrixFromVector(matrix, event.values);
            if (!haveBase) {
                System.arraycopy(matrix, 0, baseMatrix, 0, 9);
                haveBase = true;
            }
            // Cambio de ángulo respecto a la postura inicial: [1] = cabeceo, [2] = alabeo.
            SensorManager.getAngleChange(angles, matrix, baseMatrix);
            targetX = angles[2] / FULL_TILT;
            targetY = -angles[1] / FULL_TILT;
        }
        x += SMOOTHING * (clamp(targetX) - x);
        y += SMOOTHING * (clamp(targetY) - y);
        listener.onTilt(x, y);
    }

    private static float clamp(float v) {
        return Math.max(-1f, Math.min(1f, v));
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
