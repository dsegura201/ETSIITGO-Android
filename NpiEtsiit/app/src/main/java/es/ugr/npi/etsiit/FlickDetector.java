package es.ugr.npi.etsiit;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Detecta un movimiento rápido del móvil hacia la derecha o hacia la izquierda
 * usando el ACELERÓMETRO. En la guía paso a paso sirve para avanzar (derecha) o retroceder
 * (izquierda) sin tocar la pantalla: útil si el usuario lleva cosas en la mano.
 *
 * Se filtra la gravedad con un filtro paso bajo para quedarnos con la aceleración lineal.
 */
public final class FlickDetector implements SensorEventListener {

    public interface Listener {
        /** @param toRight true si el móvil se movió bruscamente hacia la derecha */
        void onFlick(boolean toRight);
    }

    /** Aceleración lineal mínima (m/s²) para considerar que es un gesto intencionado. */
    private static final float THRESHOLD = 9f;
    /** Tiempo mínimo entre dos gestos, para no disparar varios con un mismo movimiento. */
    private static final long COOLDOWN_NS = 900_000_000L;
    private static final float ALPHA = 0.8f;

    private final Listener listener;
    private SensorManager manager;
    private final float[] gravity = new float[3];
    private boolean initialised;
    private long lastFlick;

    public FlickDetector(Listener listener) {
        this.listener = listener;
    }

    /** Empieza a escuchar. Devuelve false si el dispositivo no tiene acelerómetro. */
    public boolean start(SensorManager sensorManager) {
        Sensor accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accelerometer == null) {
            return false;
        }
        manager = sensorManager;
        initialised = false;
        return sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
    }

    public void stop() {
        if (manager != null) {
            manager.unregisterListener(this);
            manager = null;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        float[] v = event.values;
        if (!initialised) {
            System.arraycopy(v, 0, gravity, 0, 3);
            initialised = true;
            return;
        }
        for (int i = 0; i < 3; i++) {
            gravity[i] = ALPHA * gravity[i] + (1 - ALPHA) * v[i];
        }
        float x = v[0] - gravity[0];
        float y = v[1] - gravity[1];
        float z = v[2] - gravity[2];
        // El movimiento debe ser claramente lateral (eje X), no una sacudida vertical al andar.
        if (Math.abs(x) > THRESHOLD
                && Math.abs(x) > 1.2f * Math.max(Math.abs(y), Math.abs(z))
                && event.timestamp - lastFlick > COOLDOWN_NS) {
            lastFlick = event.timestamp;
            listener.onFlick(x > 0);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
