package es.ugr.npi.etsiit;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * Obtiene la posición del usuario con el LocationManager del sistema (GPS + red).
 * Se usa para saber si el usuario está dentro o fuera de la facultad y para la brújula
 * que guía desde la parada de autobús.
 *
 * Informa de los problemas más habituales para que la pantalla pueda mostrar un mensaje claro:
 * falta de permiso, GPS desactivado o falta de señal.
 */
public final class LocationHelper implements LocationListener {

    public static final int PROBLEM_NO_PERMISSION = 1;
    public static final int PROBLEM_PROVIDER_OFF = 2;
    public static final int PROBLEM_TIMEOUT = 3;

    public interface Listener {
        void onLocation(Location location);

        void onProblem(int problem);
    }

    private static final long MAX_LAST_KNOWN_AGE_MS = 2 * 60 * 1000;

    private final Context context;
    private final LocationManager manager;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean once;
    private boolean running;

    private final Runnable timeoutTask = new Runnable() {
        @Override
        public void run() {
            listener.onProblem(PROBLEM_TIMEOUT);
        }
    };

    public LocationHelper(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.manager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
        this.listener = listener;
    }

    public static boolean hasPermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Empieza a pedir posiciones.
     *
     * @param singleFix true para parar tras la primera posición, false para seguir actualizando
     * @param timeoutMs si no llega ninguna posición en este tiempo se avisa con PROBLEM_TIMEOUT
     */
    @SuppressLint("MissingPermission")
    public void start(boolean singleFix, long timeoutMs) {
        stop();
        once = singleFix;
        if (manager == null || !hasPermission(context)) {
            listener.onProblem(PROBLEM_NO_PERMISSION);
            return;
        }
        boolean gps = manager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        boolean network = manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        if (!gps && !network) {
            listener.onProblem(PROBLEM_PROVIDER_OFF);
            return;
        }

        // Última posición conocida (si es reciente) para responder rápido.
        Location recent = null;
        try {
            for (String provider : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
                Location l = manager.getLastKnownLocation(provider);
                if (l != null && System.currentTimeMillis() - l.getTime() < MAX_LAST_KNOWN_AGE_MS
                        && (recent == null || l.getAccuracy() < recent.getAccuracy())) {
                    recent = l;
                }
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Sin acceso a ese proveedor: seguimos con los demás.
        }
        if (recent != null) {
            listener.onLocation(recent);
            if (once) {
                return;
            }
        }

        running = true;
        try {
            if (gps) {
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 1, this,
                        Looper.getMainLooper());
            }
            if (network) {
                manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000, 1, this,
                        Looper.getMainLooper());
            }
        } catch (SecurityException e) {
            running = false;
            listener.onProblem(PROBLEM_NO_PERMISSION);
            return;
        }
        if (timeoutMs > 0 && recent == null) {
            handler.postDelayed(timeoutTask, timeoutMs);
        }
    }

    public void stop() {
        handler.removeCallbacks(timeoutTask);
        if (running && manager != null) {
            manager.removeUpdates(this);
        }
        running = false;
    }

    @Override
    public void onLocationChanged(Location location) {
        handler.removeCallbacks(timeoutTask);
        listener.onLocation(location);
        if (once) {
            stop();
        }
    }

    // Estos tres métodos hay que implementarlos explícitamente porque en versiones antiguas
    // de Android (API < 30) son abstractos.
    @Override
    public void onProviderEnabled(String provider) {
    }

    @Override
    public void onProviderDisabled(String provider) {
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onStatusChanged(String provider, int status, Bundle extras) {
    }

    /** Distancia en metros entre una posición y un punto. */
    public static float distanceMeters(Location from, double lat, double lon) {
        float[] result = new float[1];
        Location.distanceBetween(from.getLatitude(), from.getLongitude(), lat, lon, result);
        return result[0];
    }
}
