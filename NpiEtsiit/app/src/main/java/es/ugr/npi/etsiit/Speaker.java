package es.ugr.npi.etsiit;

import android.content.Context;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/**
 * Lee en voz alta las instrucciones (accesibilidad para baja visión) usando TextToSpeech.
 * Si el motor de voz o el idioma no están disponibles se avisa con {@link StatusListener}
 * en lugar de fallar en silencio.
 */
public final class Speaker implements TextToSpeech.OnInitListener {

    public interface StatusListener {
        void onUnavailable();
    }

    private final Locale locale;
    private final StatusListener status;
    private TextToSpeech tts;
    private boolean ready;
    private String pending;

    public Speaker(Context context, Locale locale, StatusListener status) {
        this.locale = locale;
        this.status = status;
        this.tts = new TextToSpeech(context.getApplicationContext(), this);
    }

    @Override
    public void onInit(int result) {
        if (result != TextToSpeech.SUCCESS || tts == null) {
            status.onUnavailable();
            return;
        }
        int lang = tts.setLanguage(locale);
        if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
            status.onUnavailable();
            return;
        }
        ready = true;
        if (pending != null) {
            String text = pending;
            pending = null;
            speak(text);
        }
    }

    public void speak(String text) {
        if (tts == null) {
            return;
        }
        if (!ready) {
            pending = text; // el motor aún se está iniciando
            return;
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "step");
    }

    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        ready = false;
    }
}
