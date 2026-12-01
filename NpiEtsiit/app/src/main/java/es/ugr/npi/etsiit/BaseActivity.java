package es.ugr.npi.etsiit;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.MenuItem;
import android.widget.Toast;

import java.util.Locale;

/**
 * Actividad base de toda la app. Se encarga de:
 *  - aplicar el idioma elegido por el usuario (español / inglés / sistema),
 *  - aumentar el tamaño de letra si el usuario tiene baja visión,
 *  - recrear la pantalla si esas opciones cambian,
 *  - utilidades comunes: permisos, mensajes de error, vibración y navegación a lugares.
 */
public abstract class BaseActivity extends Activity {
    protected Prefs prefs;
    private String appliedConfigKey = "";

    @Override
    protected void attachBaseContext(Context base) {
        Prefs p = new Prefs(base);
        appliedConfigKey = configKey(p);
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        if (!Prefs.LANG_SYSTEM.equals(p.language())) {
            Locale locale = new Locale(p.language());
            Locale.setDefault(locale);
            cfg.setLocale(locale);
        }
        if (p.lowVision()) {
            cfg.fontScale = Math.max(cfg.fontScale, 1.3f);
        }
        super.attachBaseContext(base.createConfigurationContext(cfg));
    }

    private static String configKey(Prefs p) {
        return p.language() + "|" + p.lowVision();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Si el usuario cambió idioma o tamaño de letra en el perfil, se reconstruye la pantalla.
        if (!appliedConfigKey.equals(configKey(new Prefs(this)))) {
            recreate();
        }
    }

    /** Muestra la flecha de "volver" en la barra superior. */
    protected void enableUp() {
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ------------------------------------------------------------------ Mensajes

    protected void toast(int resId) {
        Toast.makeText(this, resId, Toast.LENGTH_LONG).show();
    }

    protected void toast(CharSequence text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    /** Diálogo de error genérico con un solo botón. */
    protected void showError(int titleRes, CharSequence message) {
        new AlertDialog.Builder(this)
                .setTitle(titleRes)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    // ------------------------------------------------------------------ Permisos

    protected boolean hasPermission(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Pide permisos. Si el sistema recomienda explicar antes por qué se necesitan
     * (el usuario ya los rechazó una vez), se muestra primero una explicación.
     */
    protected void requestWithRationale(final String[] permissions, final int requestCode,
                                        int rationaleRes) {
        boolean explain = false;
        for (String p : permissions) {
            if (shouldShowRequestPermissionRationale(p)) {
                explain = true;
            }
        }
        if (explain) {
            new AlertDialog.Builder(this)
                    .setMessage(rationaleRes)
                    .setPositiveButton(R.string.ok, (d, w) -> requestPermissions(permissions, requestCode))
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        } else {
            requestPermissions(permissions, requestCode);
        }
    }

    /** Permiso denegado de forma permanente: ofrece abrir los ajustes de la app. */
    protected void showPermissionDenied(int messageRes) {
        new AlertDialog.Builder(this)
                .setMessage(messageRes)
                .setPositiveButton(R.string.open_settings, (d, w) -> {
                    Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", getPackageName(), null));
                    startActivity(i);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    protected static boolean allGranted(int[] grantResults) {
        if (grantResults.length == 0) {
            return false;
        }
        for (int r : grantResults) {
            if (r != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ Vibración

    @SuppressWarnings("deprecation")
    protected void vibrate(long millis) {
        if (!prefs.vibration()) {
            return;
        }
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            v.vibrate(millis);
        }
    }

    // ------------------------------------------------------------------ Navegación a lugares

    /**
     * Abre la ficha de un lugar (plano de su planta + botón "Empezar"). Desde la ficha se
     * lanza la guía paso a paso con fotos, o el plano si todavía no hay ruta.
     */
    protected void openPlace(String placeId) {
        Content content = Content.get(this);
        if (content == null) {
            showError(R.string.error_title, getString(R.string.error_content));
            return;
        }
        Content.Place place = content.place(placeId);
        if (place == null) {
            toast(R.string.place_unknown);
            return;
        }
        Intent i = new Intent(this, PlaceActivity.class);
        i.putExtra(PlaceActivity.EXTRA_PLACE_ID, place.id);
        startActivity(i);
    }

    protected String placeName(Content content, String placeId) {
        Content.Place p = content.place(placeId);
        return p == null ? "" : Content.text(this, p.name);
    }
}
