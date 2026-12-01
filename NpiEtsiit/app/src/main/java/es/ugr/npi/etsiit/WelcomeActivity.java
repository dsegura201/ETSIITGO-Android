package es.ugr.npi.etsiit;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

/**
 * Primera pantalla del primer uso (como el "Hola" de un móvil nuevo): un saludo que va cambiando de idioma
 * y la lista de idiomas. Lo PRIMERO que se elige al configurar la app; después se pasa al perfil.
 * Solo sale si todavía no hay idioma elegido ni perfil (ver {@link MainActivity}).
 */
public class WelcomeActivity extends BaseActivity {
    private static final long GREETING_MS = 1900;
    private static final long FADE_MS = 280;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView greeting;
    private String[] greetings;
    private int index;
    private boolean running;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);
        Ui.edgeToEdge(this, findViewById(R.id.welcome_root), true);

        greeting = findViewById(R.id.welcome_greeting);
        greetings = getResources().getStringArray(R.array.welcome_greetings);
        greeting.setText(greetings[0]);
        greeting.setAlpha(0f);
        greeting.animate().alpha(1f).setDuration(600).start();

        findViewById(R.id.welcome_es).setOnClickListener(v -> choose("es"));
        findViewById(R.id.welcome_en).setOnClickListener(v -> choose("en"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        running = true;
        handler.postDelayed(nextGreeting, GREETING_MS);
    }

    @Override
    protected void onPause() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        super.onPause();
    }

    /** Cambia el saludo con un fundido: sale el actual, entra el siguiente en otro idioma. */
    private final Runnable nextGreeting = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            greeting.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
                index = (index + 1) % greetings.length;
                greeting.setText(greetings[index]);
                greeting.animate().alpha(1f).setDuration(FADE_MS).start();
            }).start();
            handler.postDelayed(this, GREETING_MS);
        }
    };

    /** Guarda el idioma y sigue con la creación del perfil (el idioma ya se ve en esa pantalla). */
    private void choose(String language) {
        prefs.setLanguage(language);
        prefs.setLanguageChosen(true);
        startActivity(new Intent(this, ProfileActivity.class)
                .putExtra(ProfileActivity.EXTRA_FIRST_RUN, true));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    public void onBackPressed() {
        // Es el primer paso obligatorio: no se puede saltar.
    }
}
