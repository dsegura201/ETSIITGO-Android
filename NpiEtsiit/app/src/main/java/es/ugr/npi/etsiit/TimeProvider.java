package es.ugr.npi.etsiit;

import android.content.Context;

import java.util.Calendar;
import java.util.Locale;

/**
 * Proporciona el "momento actual" de la aplicación.
 * Normalmente es la hora real, pero en modo demo se puede fijar un día y una hora
 * para enseñar en la defensa que el mismo QR devuelve información distinta según el momento.
 */
public final class TimeProvider {

    /** Instante simplificado: día de la semana y minutos desde medianoche. */
    public static final class Now {
        /** 1 = lunes ... 7 = domingo. */
        public final int day;
        /** Minutos desde las 00:00. */
        public final int minutes;
        /** true si es una hora simulada (modo demo). */
        public final boolean demo;

        Now(int day, int minutes, boolean demo) {
            this.day = day;
            this.minutes = minutes;
            this.demo = demo;
        }
    }

    private TimeProvider() {
    }

    public static Now now(Context context) {
        Prefs prefs = new Prefs(context);
        if (prefs.demoEnabled()) {
            return new Now(prefs.demoDay(), prefs.demoMinutes(), true);
        }
        Calendar cal = Calendar.getInstance();
        // Calendar: domingo = 1 ... sábado = 7  ->  lunes = 1 ... domingo = 7
        int day = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
        int minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        return new Now(day, minutes, false);
    }

    /** Convierte "HH:mm" en minutos desde medianoche. */
    public static int parse(String hhmm) {
        String[] parts = hhmm.trim().split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }

    /** Convierte minutos desde medianoche en "HH:mm". */
    public static String format(int minutes) {
        return String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
    }

    /** Nombre del día (1 = lunes ... 7 = domingo) en el idioma activo. */
    public static String dayName(Context context, int day) {
        String[] days = context.getResources().getStringArray(R.array.days);
        return days[(day - 1 + 7) % 7];
    }
}
