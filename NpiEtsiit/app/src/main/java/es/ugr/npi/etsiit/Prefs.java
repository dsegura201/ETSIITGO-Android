package es.ugr.npi.etsiit;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Acceso centralizado a las preferencias del usuario:
 * perfil (identificación), opciones de accesibilidad y modo demo.
 * Todo se guarda en local (SharedPreferences), no hay servidor.
 */
public final class Prefs {
    /** Valor de idioma que significa "usar el idioma del sistema". */
    public static final String LANG_SYSTEM = "system";

    private static final String FILE = "profile";

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- Identificación

    public String name() {
        return sp.getString("name", "");
    }

    public void setName(String value) {
        sp.edit().putString("name", value.trim()).apply();
    }

    /** El perfil existe cuando el usuario ya ha indicado su nombre. */
    public boolean hasProfile() {
        return !name().trim().isEmpty();
    }

    /** Asignaturas que cursa el usuario (ids de {@link Content.Subject}). */
    public Set<String> subjects() {
        return new HashSet<>(sp.getStringSet("subjects", new HashSet<String>()));
    }

    public void setSubjects(Set<String> value) {
        sp.edit().putStringSet("subjects", new HashSet<>(value)).apply();
    }

    /** Grupo de teoría elegido para una asignatura (A = mañana, B = tarde). Vacío si no se elige o no se ha elegido. */
    public String theoryGroup(String subjectId) {
        return sp.getString("theory_" + subjectId, "");
    }

    public void setTheoryGroup(String subjectId, String group) {
        if (group == null || group.isEmpty()) {
            sp.edit().remove("theory_" + subjectId).apply();
        } else {
            sp.edit().putString("theory_" + subjectId, group).apply();
        }
    }

    /** Grupos de teoría elegidos: id de asignatura -> grupo. */
    public Map<String, String> theoryGroups() {
        return prefixed("theory_");
    }

    /**
     * Subgrupo de prácticas elegido para una asignatura (A1, B2...). Vacío si aún no lo ha elegido.
     * Va dentro del grupo de teoría: A1 y A2 en el grupo A, B1 y B2 en el B.
     */
    public String subgroup(String subjectId) {
        return sp.getString("subgroup_" + subjectId, "");
    }

    public void setSubgroup(String subjectId, String group) {
        if (group == null || group.isEmpty()) {
            sp.edit().remove("subgroup_" + subjectId).apply();
        } else {
            sp.edit().putString("subgroup_" + subjectId, group).apply();
        }
    }

    /** Subgrupos elegidos: id de asignatura -> subgrupo (solo las asignaturas con subgrupo elegido). */
    public Map<String, String> subgroups() {
        return prefixed("subgroup_");
    }

    private Map<String, String> prefixed(String prefix) {
        Map<String, String> out = new HashMap<>();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            if (e.getKey().startsWith(prefix) && e.getValue() instanceof String
                    && !((String) e.getValue()).isEmpty()) {
                out.put(e.getKey().substring(prefix.length()), (String) e.getValue());
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- Idioma y accesibilidad

    /** "system", "es" o "en". */
    public String language() {
        return sp.getString("language", LANG_SYSTEM);
    }

    public void setLanguage(String value) {
        sp.edit().putString("language", value).apply();
    }

    /** true si el usuario ya eligió idioma en la pantalla de bienvenida del primer uso. */
    public boolean languageChosen() {
        return sp.getBoolean("language_chosen", false);
    }

    public void setLanguageChosen(boolean value) {
        sp.edit().putBoolean("language_chosen", value).apply();
    }

    /** Movilidad reducida: las rutas evitan escaleras y desniveles. */
    public boolean reducedMobility() {
        return sp.getBoolean("mobility", false);
    }

    public void setReducedMobility(boolean value) {
        sp.edit().putBoolean("mobility", value).apply();
    }

    /** Baja visión: letra grande e instrucciones habladas automáticamente. */
    public boolean lowVision() {
        return sp.getBoolean("vision", false);
    }

    public void setLowVision(boolean value) {
        sp.edit().putBoolean("vision", value).apply();
    }

    /** Controles por gestos con el móvil (mano sobre el sensor, sacudida lateral). */
    public boolean gestureControls() {
        return sp.getBoolean("gestures", true);
    }

    public void setGestureControls(boolean value) {
        sp.edit().putBoolean("gestures", value).apply();
    }

    public boolean vibration() {
        return sp.getBoolean("vibration", true);
    }

    public void setVibration(boolean value) {
        sp.edit().putBoolean("vibration", value).apply();
    }

    // ---------------------------------------------------------------- Planta actual (selector manual)

    /** Última planta elegida en el selector (o la del último QR escaneado). 0 = planta baja. */
    public int floor() {
        return sp.getInt("floor", 0);
    }

    public void setFloor(int value) {
        sp.edit().putInt("floor", value).apply();
    }

    // ---------------------------------------------------------------- Amigos (QR personal)

    /** Identificador anónimo del usuario (8 caracteres). Se crea la primera vez y ya no cambia. */
    public String userId() {
        DemoUsers demo = DemoUsers.get(demoUser());
        if (demo != null) {
            return demo.id; // usuario de la demo: identificador fijo (su QR no cambia)
        }
        String id = sp.getString("userId", "");
        if (id.isEmpty()) {
            SecureRandom random = new SecureRandom();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                sb.append(Integer.toHexString(random.nextInt(16)));
            }
            id = sb.toString();
            sp.edit().putString("userId", id).apply();
        }
        return id;
    }

    /** Usuario de la demo con el que se registró ("maria" o "antonio"), o "" si se registró a mano. */
    public String demoUser() {
        return sp.getString("demoUser", "");
    }

    public void setDemoUser(String value) {
        sp.edit().putString("demoUser", value == null ? "" : value).apply();
    }

    /** Datos que el usuario comparte con sus amigos: pares {clave de categoría, respuesta}. */
    public List<String[]> favorites() {
        List<String[]> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString("favorites", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONArray kv = arr.getJSONArray(i);
                out.add(new String[]{kv.getString(0), kv.getString(1)});
            }
        } catch (JSONException e) {
            out.clear();
        }
        return out;
    }

    public void setFavorites(List<String[]> value) {
        JSONArray arr = new JSONArray();
        for (String[] kv : value) {
            arr.put(new JSONArray().put(kv[0]).put(kv[1]));
        }
        sp.edit().putString("favorites", arr.toString()).apply();
    }

    // ---------------------------------------------------------------- Dónde estoy (origen de las rutas)

    /**
     * Lugar donde el usuario dice estar (id de lugar), o "" para "la entrada de la ETSIIT".
     * Las rutas dentro de la facultad se calculan desde aquí. Un QR escaneado también lo fija.
     */
    public String origin() {
        return sp.getString("origin", "");
    }

    public void setOrigin(String placeId) {
        sp.edit().putString("origin", placeId == null ? "" : placeId).apply();
    }

    // ---------------------------------------------------------------- Modo demo (hora simulada)

    public boolean demoEnabled() {
        return sp.getBoolean("demo", false);
    }

    public void setDemoEnabled(boolean value) {
        sp.edit().putBoolean("demo", value).apply();
    }

    /** Día simulado: 1 = lunes ... 7 = domingo. */
    public int demoDay() {
        return sp.getInt("demoDay", 1);
    }

    public void setDemoDay(int value) {
        sp.edit().putInt("demoDay", value).apply();
    }

    /** Hora simulada, en minutos desde las 00:00. */
    public int demoMinutes() {
        return sp.getInt("demoMinutes", 9 * 60 + 30);
    }

    public void setDemoMinutes(int value) {
        sp.edit().putInt("demoMinutes", value).apply();
    }
}
