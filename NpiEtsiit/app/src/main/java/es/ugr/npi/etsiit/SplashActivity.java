package es.ugr.npi.etsiit;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/**
 * Bienvenida: enseña el logo y el nombre de la app un momento y abre la pantalla principal.
 * Es la actividad de lanzamiento, así que solo sale al abrir la app (no al volver a ella).
 */
public class SplashActivity extends BaseActivity {
    private static final long SHOW_MS = 1400;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean timeUp;
    private boolean resumed;
    private boolean launched;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        Ui.edgeToEdge(this, findViewById(R.id.splash_content), false);

        animateIn(findViewById(R.id.splash_logo), 0, true);
        animateIn(findViewById(R.id.splash_name), 150, false);
        animateIn(findViewById(R.id.splash_tagline), 280, false);

        handler.postDelayed(() -> {
            timeUp = true;
            launchIfReady();
        }, SHOW_MS);
    }

    private static void animateIn(View v, long delay, boolean scale) {
        v.setAlpha(0f);
        if (scale) {
            v.setScaleX(0.86f);
            v.setScaleY(0.86f);
        } else {
            v.setTranslationY(18f);
        }
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setStartDelay(delay).setDuration(520).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        launchIfReady();
    }

    @Override
    protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Abre la pantalla principal cuando ha pasado el tiempo y la bienvenida está a la vista. */
    private void launchIfReady() {
        if (launched || !timeUp || !resumed || isFinishing()) {
            return;
        }
        launched = true;
        startActivity(new Intent(this, MainActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
