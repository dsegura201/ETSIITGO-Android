package es.ugr.npi.etsiit;

import android.app.Activity;
import android.content.Intent;
import android.location.Location;
import android.view.View;
import android.widget.TextView;

/**
 * Pastilla con el estado de la ubicación ("Estás en la ETSIIT" / "A 1,4 km · Cómo llegar").
 * Solo se usa en la pantalla principal. Si el usuario está fuera, tocarla abre las rutas para
 * llegar. Si falta el permiso o el GPS está apagado, la pastilla es un botón para arreglarlo.
 */
final class LocationChip implements LocationHelper.Listener {
    private static final float FAR_METERS = 50000f;

    private final Activity activity;
    private final Content content;
    private final View chip;
    private final TextView text;
    private final View dot;
    private final LocationHelper helper;
    private final Runnable askPermission;

    LocationChip(Activity activity, Content content, View chip, TextView text, View dot,
                 Runnable askPermission) {
        this.askPermission = askPermission;
        this.activity = activity;
        this.content = content;
        this.chip = chip;
        this.text = text;
        this.dot = dot;
        this.helper = new LocationHelper(activity, this);
    }

    void start() {
        if (!LocationHelper.hasPermission(activity)) {
            show(activity.getString(R.string.chip_enable_location), R.drawable.dot_gray, false);
            chip.setOnClickListener(v -> askPermission.run());
            chip.setClickable(true);
            return;
        }
        show(activity.getString(R.string.locating), R.drawable.dot_gray, false);
        helper.start(true, 20000);
    }

    void stop() {
        helper.stop();
    }

    private void show(String message, int dotRes, boolean outside) {
        text.setText(message);
        dot.setBackgroundResource(dotRes);
        if (outside) {
            chip.setOnClickListener(v -> activity.startActivity(new Intent(activity, BrowseActivity.class)
                    .putExtra(BrowseActivity.EXTRA_MODE, BrowseActivity.MODE_OUTSIDE)));
            chip.setClickable(true);
            chip.setContentDescription(message);
        } else {
            chip.setOnClickListener(null);
            chip.setClickable(false);
            chip.setContentDescription(null);
        }
    }

    @Override
    public void onLocation(Location location) {
        float meters = LocationHelper.distanceMeters(location, content.buildingLat, content.buildingLon);
        if (meters <= content.buildingRadius) {
            show(activity.getString(R.string.chip_inside), R.drawable.dot_green, false);
        } else if (meters >= FAR_METERS) {
            show(activity.getString(R.string.chip_far, Math.round(meters / 1000f)), R.drawable.dot_amber, true);
        } else {
            String distance = meters >= 1000
                    ? activity.getString(R.string.distance_km, meters / 1000f)
                    : activity.getString(R.string.distance_m, Math.round(meters));
            show(activity.getString(R.string.chip_outside, distance), R.drawable.dot_amber, true);
        }
    }

    @Override
    public void onProblem(int problem) {
        if (problem == LocationHelper.PROBLEM_NO_PERMISSION) {
            start();
        } else if (problem == LocationHelper.PROBLEM_PROVIDER_OFF) {
            show(activity.getString(R.string.chip_location_off), R.drawable.dot_gray, false);
            chip.setOnClickListener(v -> activity.startActivity(
                    new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
            chip.setClickable(true);
        } else {
            show(activity.getString(R.string.chip_no_fix), R.drawable.dot_gray, false);
        }
    }
}
