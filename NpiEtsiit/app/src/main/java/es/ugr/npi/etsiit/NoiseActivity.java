package es.ugr.npi.etsiit;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import java.util.Locale;

/**
 * Control de ruido de la biblioteca (sensor: MICRÓFONO).
 *
 * Mide el volumen ambiente y lo muestra como silencio / moderado / ruidoso. Si el ruido es alto
 * de forma sostenida, AVISA con un mensaje en pantalla y VIBRACIÓN (sin voz: en una biblioteca no debe sonar nada).
 *
 * Privacidad: solo se calcula un número (decibelios) por cada trozo de sonido y el audio se
 * descarta al momento; no se graba ni se guarda ni se envía nada. Además solo mide mientras la
 * pantalla está abierta (se para al salir de ella o al pulsar "Pausar").
 */
public class NoiseActivity extends BaseActivity {
    private static final int REQ_MIC = 30;
    private static final int SAMPLE_RATE = 16000;
    /** 4000 muestras a 16 kHz = 250 ms por medición. */
    private static final int CHUNK = 4000;
    /** Ruido alto durante este tiempo seguido para avisar... */
    private static final long LOUD_MILLIS = 5000;
    /** ...y no repetir el aviso hasta pasado este tiempo. */
    private static final long COOLDOWN_MILLIS = 30000;

    private TextView dbText;
    private TextView stateText;
    private TextView legendText;
    private NoiseBarView bar;
    private View alertBanner;
    private Button pauseButton;

    private final NoiseLevel.AlertTracker tracker =
            new NoiseLevel.AlertTracker(LOUD_MILLIS, COOLDOWN_MILLIS);
    private Thread worker;
    private volatile boolean running;
    private boolean paused;
    private float smoothed = Float.NaN;
    private int shownState = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_noise);
        enableUp();
        setTitle(R.string.noise_title);
        // En la biblioteca el móvil suele estar quieto sobre la mesa: que la pantalla no se apague.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        dbText = findViewById(R.id.noise_db);
        stateText = findViewById(R.id.noise_state);
        legendText = findViewById(R.id.noise_legend);
        bar = findViewById(R.id.noise_bar);
        alertBanner = findViewById(R.id.noise_alert_banner);
        pauseButton = findViewById(R.id.noise_pause);

        legendText.setText(getString(R.string.noise_legend,
                NoiseLevel.QUIET_MAX_DB, NoiseLevel.MODERATE_MAX_DB));
        showWaiting(R.string.noise_measuring);

        pauseButton.setOnClickListener(v -> togglePause());

        // El móvil puede no tener micrófono (algunas tabletas, emuladores...).
        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
            pauseButton.setEnabled(false);
            new AlertDialog.Builder(this)
                    .setTitle(R.string.error_title)
                    .setMessage(R.string.error_no_microphone)
                    .setCancelable(false)
                    .setPositiveButton(R.string.ok, (d, w) -> finish())
                    .show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumeMeasuring();
    }

    /** Empieza a medir si hay micrófono, no está en pausa y se ha concedido el permiso. */
    private void resumeMeasuring() {
        if (!pauseButton.isEnabled() || paused) {
            return;
        }
        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            startMeasuring();
        } else {
            requestWithRationale(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC,
                    R.string.rationale_microphone);
        }
    }

    @Override
    protected void onPause() {
        stopMeasuring();
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_MIC) {
            return;
        }
        if (allGranted(grantResults)) {
            startMeasuring();
        } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            showPermissionDenied(R.string.permission_microphone_denied);
        } else {
            toast(R.string.permission_microphone_denied_short);
        }
    }

    // ------------------------------------------------------------------ Medición

    private void startMeasuring() {
        if (worker != null) {
            return;
        }
        int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBuffer <= 0) {
            showError(R.string.error_title, getString(R.string.error_microphone,
                    getString(R.string.error_microphone_unsupported)));
            return;
        }
        AudioRecord record = null;
        try {
            record = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuffer, CHUNK * 4));
            if (record.getState() != AudioRecord.STATE_INITIALIZED) {
                record.release();
                showError(R.string.error_title, getString(R.string.error_microphone_busy));
                return;
            }
            record.startRecording();
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                // Otra app (una llamada, por ejemplo) está usando el micrófono.
                record.release();
                showError(R.string.error_title, getString(R.string.error_microphone_busy));
                return;
            }
        } catch (SecurityException e) {
            if (record != null) {
                record.release();
            }
            showPermissionDenied(R.string.permission_microphone_denied);
            return;
        } catch (RuntimeException e) {
            if (record != null) {
                record.release();
            }
            showError(R.string.error_title,
                    getString(R.string.error_microphone, String.valueOf(e.getMessage())));
            return;
        }

        final AudioRecord source = record;
        smoothed = Float.NaN;
        tracker.reset();
        showWaiting(R.string.noise_measuring);
        running = true;
        worker = new Thread(() -> readLoop(source), "noise-meter");
        worker.start();
    }

    /** Hilo de medición: lee un trozo de sonido, saca los decibelios y descarta el audio. */
    private void readLoop(AudioRecord source) {
        short[] buffer = new short[CHUNK];
        try {
            while (running) {
                int read = source.read(buffer, 0, CHUNK);
                if (read < 0) {
                    runOnUiThread(() -> {
                        if (running) {
                            showError(R.string.error_title, getString(R.string.error_microphone,
                                    getString(R.string.error_microphone_lost)));
                        }
                    });
                    break;
                }
                if (read > 0) {
                    final float db = NoiseLevel.toDb(NoiseLevel.rmsDbfs(buffer, read));
                    runOnUiThread(() -> onSample(db));
                }
            }
        } finally {
            try {
                source.stop();
            } catch (RuntimeException ignored) {
                // ya estaba parado
            }
            source.release();
        }
    }

    private void stopMeasuring() {
        running = false;
        Thread t = worker;
        worker = null;
        if (t != null) {
            try {
                t.join(600); // espera a que se libere el micrófono antes de reanudar
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void togglePause() {
        paused = !paused;
        if (paused) {
            stopMeasuring();
            alertBanner.setVisibility(View.GONE);
            pauseButton.setText(R.string.noise_resume);
            showWaiting(R.string.noise_paused);
        } else {
            pauseButton.setText(R.string.noise_pause);
            resumeMeasuring();
        }
    }

    // ------------------------------------------------------------------ Pantalla

    private void showWaiting(int messageRes) {
        dbText.setText(R.string.noise_no_value);
        dbText.setTextColor(getResources().getColor(R.color.text_secondary, null));
        setState(-1, getString(messageRes), R.color.text_secondary);
        bar.setLevel(0);
    }

    private void onSample(float db) {
        if (!running) {
            return;
        }
        smoothed = NoiseLevel.smooth(smoothed, db);
        int state = NoiseLevel.classify(smoothed);
        int color = state == NoiseLevel.QUIET ? R.color.tint_green_fg
                : state == NoiseLevel.MODERATE ? R.color.tint_yellow_fg : R.color.tint_red_fg;
        int label = state == NoiseLevel.QUIET ? R.string.noise_state_quiet
                : state == NoiseLevel.MODERATE ? R.string.noise_state_moderate
                : R.string.noise_state_loud;
        dbText.setText(String.format(Locale.US, "%d dB", Math.round(smoothed)));
        dbText.setTextColor(getResources().getColor(color, null));
        setState(state, getString(label), color);
        bar.setLevel(smoothed);

        if (state != NoiseLevel.LOUD) {
            alertBanner.setVisibility(View.GONE);
        }
        if (tracker.update(smoothed, SystemClock.elapsedRealtime())) {
            raiseAlert();
        }
    }

    /** Cambia el texto de estado solo cuando cambia, para que el lector de pantalla no repita. */
    private void setState(int state, String text, int colorRes) {
        stateText.setTextColor(getResources().getColor(colorRes, null));
        if (state != shownState || !text.contentEquals(stateText.getText())) {
            stateText.setText(text);
            shownState = state;
        }
    }

    /** El aviso: mensaje en pantalla y vibración (nada de voz). */
    private void raiseAlert() {
        alertBanner.setVisibility(View.VISIBLE);
        vibrate(600);
    }
}
