package es.ugr.npi.etsiit;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.RectF;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * GUÍA PASO A PASO CON FOTOS (funcionalidad principal).
 *
 * La navegación es "por trozos": cada paso muestra una foto del sitio y un texto
 * ("Ve al hall", "Cuando llegues, entra por aquí"), con la puerta o zona importante resaltada
 * encima de la foto. Las rutas están en assets/content.json.
 *
 * Se puede avanzar de tres formas:
 *  - botones Anterior / Siguiente,
 *  - pasando la mano por encima del sensor de PROXIMIDAD (siguiente),
 *  - moviendo el móvil bruscamente a la derecha / izquierda (ACELERÓMETRO: siguiente / anterior).
 *
 * Accesibilidad: lectura en voz alta (TextToSpeech), letra grande y vibración al cambiar de paso;
 * con movilidad reducida se usa la variante de la ruta sin escaleras si existe.
 */
public class NavigationActivity extends BaseActivity {
    public static final String EXTRA_ROUTE_ID = "route_id";
    /** Opcional: id del lugar de destino. Si hay mapa interior, la ruta se calcula desde donde estás. */
    public static final String EXTRA_DEST_PLACE = "dest_place";
    /** Opcional: fuerza la variante sin escaleras (true) o la normal (false). Si falta, se usa el perfil. */
    public static final String EXTRA_STEP_FREE = "step_free";

    private Content content;
    private Content.Route route;
    /** Lugar al que se va (para el aviso de llegada y la información del aula). */
    private String destId;
    private List<Content.Step> steps;
    private int index;

    private TextView counter;
    private HighlightImageView image;
    private TextView stepText;
    private TextView hint;
    private ProgressBar progress;
    private View prev;
    private Button next;

    private Speaker speaker;
    private FlickDetector flick;
    private WaveDetector wave;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_navigation);
        findViewById(R.id.nav_back).setOnClickListener(v -> finish());
        // Fondo oscuro de borde a borde: los iconos de la barra de estado van en claro.
        Ui.edgeToEdge(this, findViewById(R.id.nav_content), false);
        getWindow().setNavigationBarColor(getColor(R.color.ink));

        content = Content.get(this);
        String routeId = getIntent().getStringExtra(EXTRA_ROUTE_ID);
        String destPlace = getIntent().getStringExtra(EXTRA_DEST_PLACE);
        boolean stepFree = getIntent().hasExtra(EXTRA_STEP_FREE)
                ? getIntent().getBooleanExtra(EXTRA_STEP_FREE, false)
                : prefs.reducedMobility();

        // 1) Mapa interior: la ruta se calcula desde donde el usuario dice estar.
        GraphRoute graph = content == null || destPlace == null ? null
                : GraphRoute.build(this, content, prefs.origin(), destPlace, stepFree);
        if (graph != null && (graph.status == GraphRoute.OK || graph.status == GraphRoute.NO_STEP_FREE)) {
            destId = destPlace;
            steps = graph.steps;
            String title = getString(R.string.go_to_place, placeName(content, destPlace));
            setTitle(title);
            ((TextView) findViewById(R.id.nav_title)).setText(title);
            if (graph.status == GraphRoute.NO_STEP_FREE) {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.error_title)
                        .setMessage(R.string.no_step_free_route)
                        .setPositiveButton(R.string.ok, null)
                        .show();
            }
        } else {
            // 2) Ruta escrita a mano (también las de fuera: autobús, metro...).
            if (routeId == null) {
                routeId = destPlace;
            }
            route = content == null ? null : content.route(routeId);
            if (route == null || route.steps.isEmpty()) {
                showError(R.string.error_title, getString(graph != null && graph.status == GraphRoute.NO_PATH
                        ? R.string.route_no_path : R.string.route_not_available));
                return;
            }
            destId = route.id;
            String title = Content.text(this, route.title).isEmpty()
                    ? placeName(content, route.id) : Content.text(this, route.title);
            setTitle(title);
            ((TextView) findViewById(R.id.nav_title)).setText(title);

            // Con movilidad reducida (o si se pidió en la ficha del lugar) se usa la variante sin
            // escaleras, si la ruta la tiene.
            steps = route.steps;
            if (stepFree) {
                if (!route.stepsStepFree.isEmpty()) {
                    steps = route.stepsStepFree;
                } else {
                    Content.Place place = content.place(route.id);
                    if (place != null && !place.stepFree) {
                        new AlertDialog.Builder(this)
                                .setTitle(R.string.error_title)
                                .setMessage(R.string.no_step_free_route)
                                .setPositiveButton(R.string.ok, null)
                                .show();
                    }
                }
            }
        }

        counter = findViewById(R.id.nav_counter);
        image = findViewById(R.id.nav_image);
        stepText = findViewById(R.id.nav_text);
        hint = findViewById(R.id.nav_hint);
        progress = findViewById(R.id.nav_progress);
        prev = findViewById(R.id.nav_prev);
        next = findViewById(R.id.nav_next);
        View speak = findViewById(R.id.nav_speak);

        progress.setMax(steps.size());
        prev.setOnClickListener(v -> go(-1));
        next.setOnClickListener(v -> go(+1));
        speak.setOnClickListener(v -> speakCurrent());

        if (prefs.lowVision()) {
            speaker = createSpeaker(); // baja visión: se leen las instrucciones automáticamente
        }
        showStep();
    }

    private Speaker createSpeaker() {
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        return new Speaker(this, locale, () -> toast(R.string.tts_unavailable));
    }

    private void speakCurrent() {
        if (steps == null) {
            return;
        }
        if (speaker == null) {
            speaker = createSpeaker();
        }
        speaker.speak(Content.stepText(this, steps.get(index)));
    }

    // ------------------------------------------------------------------ Pasos

    private void go(int delta) {
        int target = index + delta;
        if (target < 0) {
            return;
        }
        if (target >= steps.size()) {
            arrived();
            return;
        }
        index = target;
        vibrate(40);
        showStep();
    }

    private void showStep() {
        Content.Step step = steps.get(index);
        String text = Content.stepText(this, step);

        counter.setText(getString(R.string.step_of, index + 1, steps.size()));
        progress.setProgress(index + 1);
        stepText.setText(text);

        int resId = getResources().getIdentifier(step.photo, "drawable", getPackageName());
        image.setImageResource(resId != 0 ? resId : R.drawable.photo_missing);
        image.setContentDescription(text);
        if (step.hasHighlight) {
            image.setHighlight(new RectF(step.x, step.y, step.x + step.w, step.y + step.h), step.circle);
        } else {
            image.clearHighlight();
        }

        prev.setEnabled(index > 0);
        next.setText(index == steps.size() - 1 ? R.string.finish : R.string.next);

        if (speaker != null) {
            speaker.speak(text);
        }
    }

    /** Último paso completado: avisa de que se ha llegado y ofrece ver información del aula. */
    private void arrived() {
        vibrate(200);
        // Al llegar a la biblioteca se activa solo el control de ruido (pide el micrófono si hace falta).
        if ("library".equals(destId)) {
            toast(R.string.noise_auto_started);
            startActivity(new Intent(this, NoiseActivity.class));
            finish();
            return;
        }
        String name = placeName(content, destId);
        String message = name.isEmpty()
                ? getString(R.string.arrived_generic)
                : getString(R.string.arrived_at, name);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(R.string.arrived_title)
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton(R.string.done, (d, w) -> finish());
        final Content.Place place = content.place(destId);
        if (place != null) {
            b.setNeutralButton(R.string.room_info, (d, w) -> {
                Intent i = new Intent(this, RoomInfoActivity.class);
                i.putExtra(RoomInfoActivity.EXTRA_ROOM_ID, place.id);
                startActivity(i);
                finish();
            });
        }
        b.show();
    }

    // ------------------------------------------------------------------ Sensores (mano / sacudida)

    @Override
    protected void onResume() {
        super.onResume();
        if (steps == null) {
            return; // la ruta no se pudo cargar: ya se avisó al usuario en onCreate
        }
        if (!prefs.gestureControls()) {
            hint.setText(R.string.hint_buttons_only);
            return;
        }
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        flick = new FlickDetector(toRight -> go(toRight ? +1 : -1));
        wave = new WaveDetector(() -> go(+1));
        boolean flickOk = flick.start(sm);
        boolean waveOk = wave.start(sm);
        if (flickOk && waveOk) {
            hint.setText(R.string.hint_gestures);
        } else if (flickOk) {
            hint.setText(R.string.hint_no_proximity);
        } else if (waveOk) {
            hint.setText(R.string.hint_no_accelerometer);
        } else {
            hint.setText(R.string.hint_buttons_only);
        }
    }

    @Override
    protected void onPause() {
        // Los sensores se liberan al salir de la pantalla para no gastar batería.
        if (flick != null) {
            flick.stop();
            flick = null;
        }
        if (wave != null) {
            wave.stop();
            wave = null;
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (speaker != null) {
            speaker.shutdown();
            speaker = null;
        }
        super.onDestroy();
    }
}
