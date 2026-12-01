package es.ugr.npi.etsiit;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;

/**
 * Guía desde una parada (autobús / metro) hasta la facultad con una BRÚJULA:
 *  - GPS: posición del usuario -> rumbo y distancia hasta la entrada de la ETSIIT.
 *  - Sensor de rotación (fusiona giroscopio, acelerómetro y magnetómetro): hacia dónde mira el móvil.
 * La flecha apunta hacia donde hay que caminar. También se puede abrir la guía con fotos
 * del recorrido desde la parada.
 */
public class CompassActivity extends BaseActivity
        implements SensorEventListener, LocationHelper.Listener {
    public static final String EXTRA_OUTSIDE_ID = "outside_id";
    private static final int REQ_LOCATION = 30;
    private static final float ARRIVED_METERS = 40f;

    private Content content;
    private Content.Outside option;

    private ArrowView arrow;
    private TextView distanceText;
    private TextView statusText;

    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private LocationHelper locationHelper;

    private final float[] rotationMatrix = new float[9];
    private final float[] remapped = new float[9];
    private final float[] orientation = new float[3];

    private Location lastLocation;
    private float declination;
    private float smoothedHeading;
    private boolean headingInitialised;
    private float bearingToTarget;
    private boolean hasBearing;
    private boolean arrivedShown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_compass);
        enableUp();
        setTitle(R.string.compass_title);

        content = Content.get(this);
        option = content == null ? null : content.outside(getIntent().getStringExtra(EXTRA_OUTSIDE_ID));
        if (option == null) {
            showError(R.string.error_title, getString(R.string.error_content));
            return;
        }

        ((TextView) findViewById(R.id.compass_option)).setText(
                option.emoji + "  " + Content.text(this, option.title));
        ((TextView) findViewById(R.id.compass_get_off)).setText(Content.text(this, option.getOff));
        arrow = findViewById(R.id.compass_arrow);
        distanceText = findViewById(R.id.compass_distance);
        statusText = findViewById(R.id.compass_status);

        Button photoGuide = findViewById(R.id.compass_photo_guide);
        if (content.route(option.walkRoute) == null) {
            photoGuide.setEnabled(false);
        }
        photoGuide.setOnClickListener(v -> {
            Intent i = new Intent(this, NavigationActivity.class);
            i.putExtra(NavigationActivity.EXTRA_ROUTE_ID, option.walkRoute);
            startActivity(i);
        });

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        locationHelper = new LocationHelper(this, this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (option == null) {
            return;
        }
        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
        } else {
            statusText.setText(R.string.compass_no_sensor);
        }
        if (LocationHelper.hasPermission(this)) {
            statusText.setText(R.string.locating);
            locationHelper.start(false, 25000);
        } else {
            requestWithRationale(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION, R.string.rationale_location);
        }
    }

    @Override
    protected void onPause() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        if (locationHelper != null) {
            locationHelper.stop();
        }
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_LOCATION) {
            return;
        }
        if (allGranted(grantResults) || LocationHelper.hasPermission(this)) {
            statusText.setText(R.string.locating);
            locationHelper.start(false, 25000);
        } else {
            statusText.setText(R.string.status_location_unknown);
            if (!shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                showPermissionDenied(R.string.permission_location_denied);
            }
        }
    }

    // ------------------------------------------------------------------ Posición (GPS)

    @Override
    public void onLocation(Location location) {
        lastLocation = location;
        GeomagneticField field = new GeomagneticField((float) location.getLatitude(),
                (float) location.getLongitude(), (float) location.getAltitude(),
                System.currentTimeMillis());
        declination = field.getDeclination(); // para convertir norte magnético en norte geográfico

        Location target = new Location("target");
        target.setLatitude(content.buildingLat);
        target.setLongitude(content.buildingLon);
        float meters = location.distanceTo(target);
        float bearing = location.bearingTo(target); // -180..180
        bearingToTarget = (bearing + 360f) % 360f;
        hasBearing = true;

        statusText.setText(R.string.compass_following);
        distanceText.setText(meters >= 1000
                ? getString(R.string.distance_km, meters / 1000f)
                : getString(R.string.distance_m, Math.round(meters)));

        if (meters < ARRIVED_METERS && !arrivedShown) {
            arrivedShown = true;
            new AlertDialog.Builder(this)
                    .setTitle(R.string.compass_arrived_title)
                    .setMessage(R.string.compass_arrived_message)
                    .setPositiveButton(R.string.compass_where_to, (d, w) -> {
                        startActivity(new Intent(this, BrowseActivity.class)
                                .putExtra(BrowseActivity.EXTRA_MODE, BrowseActivity.MODE_PLACES));
                        finish();
                    })
                    .setNegativeButton(R.string.close, null)
                    .show();
        }
    }

    @Override
    public void onProblem(int problem) {
        switch (problem) {
            case LocationHelper.PROBLEM_NO_PERMISSION:
                statusText.setText(R.string.status_location_unknown);
                break;
            case LocationHelper.PROBLEM_PROVIDER_OFF:
                statusText.setText(R.string.banner_location_off);
                new AlertDialog.Builder(this)
                        .setMessage(R.string.banner_location_off)
                        .setPositiveButton(R.string.open_location_settings,
                                (d, w) -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                        .setNegativeButton(R.string.cancel, null)
                        .show();
                break;
            default:
                statusText.setText(R.string.compass_waiting_gps);
                break;
        }
    }

    // ------------------------------------------------------------------ Orientación del móvil

    @Override
    public void onSensorChanged(SensorEvent event) {
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
        float[] matrix = rotationMatrix;
        // Si el móvil está casi vertical (lo normal al caminar mirando la pantalla), el azimut
        // se calcula con el eje de la cámara trasera para que sea estable.
        if (Math.abs(rotationMatrix[7]) > 0.7f) {
            SensorManager.remapCoordinateSystem(rotationMatrix, SensorManager.AXIS_X,
                    SensorManager.AXIS_Z, remapped);
            matrix = remapped;
        }
        SensorManager.getOrientation(matrix, orientation);
        float heading = (float) Math.toDegrees(orientation[0]) + declination; // norte geográfico
        heading = (heading + 360f) % 360f;

        // Suavizado circular para que la flecha no tiemble.
        if (!headingInitialised) {
            smoothedHeading = heading;
            headingInitialised = true;
        } else {
            float delta = ((heading - smoothedHeading + 540f) % 360f) - 180f;
            smoothedHeading = (smoothedHeading + 0.15f * delta + 360f) % 360f;
        }

        if (hasBearing && arrow != null) {
            arrow.setAngle((bearingToTarget - smoothedHeading + 360f) % 360f);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
