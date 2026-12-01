package es.ugr.npi.etsiit;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Amigos y código QR personal.
 *
 * Cada usuario elige sus gustos en DESPLEGABLES (color, película, serie...), así que el QR no lleva
 * texto libre sino el número de la opción elegida: es muy corto y se lee bien de pantalla a pantalla.
 *     ETSIIT-F2|<id>|<nombre>|<c><n>|<c><n>...
 *     ETSIIT-F2|a1b2c3d4|David|c4|m0|s0
 *       id     = identificador anónimo del usuario (8 hex, se crea una vez; evita duplicar amigos)
 *       nombre = hasta 20 caracteres
 *       ~<pin> = (opcional) 6 cifras para emparejar en directo con Nearby; los lectores antiguos lo ignoran
 *       c<n>   = categoría (letra de {@link #CODES}) + opción elegida (0-9, a-z). Cada móvil traduce
 *                categoría y opción a su idioma con los arrays {@code fav_categories} y {@code fav_opts_<clave>}.
 * Al escanearlo, el otro móvil lo guarda en local (lista de amigos) y muestra todos esos datos.
 */
public final class Friends {
    public static final String PREFIX = "ETSIIT-F2|";
    public static final int MAX_NAME = 20;

    /** Categorías del desplegable (mismo orden que el array de textos {@code fav_categories}). */
    public static final String[] KEYS = {"color", "movie", "series", "music", "food", "sport",
            "hobby", "game", "book", "subject", "anime", "place"};
    /** Letra que identifica cada categoría dentro del QR (mismo orden que {@link #KEYS}). */
    private static final String CODES = "cmsufphgbanl";

    private static final String FILE = "friends";

    /** Tarjeta de una persona: lo que su QR comparte. */
    public static final class Card {
        public String id = "";
        public String name = "";
        /** Código de emparejamiento de un solo uso (6 cifras) que va en el QR; vacío si no hay. Ver {@link NearbyLink}. */
        public String pin = "";
        /** clave de categoría -> número de la opción elegida (texto: "0", "1"...). */
        public final Map<String, String> items = new LinkedHashMap<>();
    }

    private final SharedPreferences sp;

    public Friends(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ QR

    public static boolean isFriendCode(String raw) {
        return raw != null && raw.trim().startsWith(PREFIX);
    }

    /** Texto que va dentro del QR. */
    public static String encode(Card card) {
        StringBuilder sb = new StringBuilder(PREFIX);
        sb.append(card.id).append('|').append(clean(card.name, MAX_NAME));
        for (Map.Entry<String, String> e : card.items.entrySet()) {
            int k = indexOf(e.getKey());
            int option = optionNumber(e.getValue());
            if (k >= 0 && option >= 0) {
                sb.append('|').append(CODES.charAt(k)).append(Character.forDigit(option, 36));
            }
        }
        if (card.pin != null && card.pin.matches("\\d{6}")) {
            sb.append("|~").append(card.pin);
        }
        return sb.toString();
    }

    /** Lee el texto de un QR de amigo. Devuelve null si no es válido (nunca lanza excepciones). */
    public static Card decode(String raw) {
        if (!isFriendCode(raw) || raw.length() > 400) {
            return null;
        }
        String[] parts = raw.trim().substring(PREFIX.length()).split("\\|", -1);
        if (parts.length < 2 || !parts[0].matches("[A-Za-z0-9]{4,16}")) {
            return null;
        }
        Card c = new Card();
        c.id = parts[0];
        c.name = clean(parts[1], MAX_NAME);
        if (c.name.isEmpty()) {
            return null;
        }
        for (int i = 2; i < parts.length; i++) {
            if (parts[i].matches("~\\d{6}")) {
                c.pin = parts[i].substring(1);
                continue;
            }
            if (parts[i].length() != 2) {
                continue;
            }
            int k = CODES.indexOf(parts[i].charAt(0));
            int option = Character.digit(parts[i].charAt(1), 36);
            if (k >= 0 && option >= 0) {
                c.items.put(KEYS[k], String.valueOf(option));
            }
        }
        return c;
    }

    private static int indexOf(String key) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(key)) {
                return i;
            }
        }
        return -1;
    }

    /** Número de opción (0-35) o -1 si no es válido. */
    private static int optionNumber(String value) {
        try {
            int n = Integer.parseInt(value);
            return n >= 0 && n < 36 ? n : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Sin el separador ni saltos de línea, recortado y sin espacios sobrantes. */
    private static String clean(String s, int max) {
        String t = s == null ? "" : s.replace('|', ' ').replaceAll("[\\r\\n\\t]", " ").trim();
        return clip(t, max).trim();
    }

    /** Etiqueta de una categoría en el idioma de la app (o la propia clave si es desconocida). */
    public static String label(Context context, String key) {
        String[] labels = context.getResources().getStringArray(R.array.fav_categories);
        int k = indexOf(key);
        return k >= 0 && k < labels.length ? labels[k] : key;
    }

    /** Opciones del desplegable de una categoría, en el idioma de la app. */
    public static String[] options(Context context, String key) {
        int id = context.getResources().getIdentifier("fav_opts_" + key, "array", context.getPackageName());
        return id == 0 ? new String[0] : context.getResources().getStringArray(id);
    }

    /** Texto de la opción elegida, o null si el número no corresponde a ninguna opción. */
    public static String optionText(Context context, String key, String value) {
        String[] options = options(context, key);
        int n = optionNumber(value);
        return n >= 0 && n < options.length ? options[n] : null;
    }

    /** "Color favorito: Azul" por línea (o separados por {@code separator}); salta lo que no se entienda. */
    public static String summary(Context context, Card card, String separator) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : card.items.entrySet()) {
            String text = optionText(context, e.getKey(), e.getValue());
            if (text == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(separator);
            }
            sb.append(label(context, e.getKey())).append(": ").append(text);
        }
        return sb.toString();
    }

    /** Mi propia tarjeta, a partir del perfil guardado. */
    public static Card mine(Prefs prefs) {
        Card c = new Card();
        c.id = prefs.userId();
        c.name = clean(prefs.name(), MAX_NAME);
        for (String[] kv : prefs.favorites()) {
            if (indexOf(kv[0]) >= 0 && optionNumber(kv[1]) >= 0) {
                c.items.put(kv[0], kv[1]);
            }
        }
        return c;
    }

    // ------------------------------------------------------------------ Lista de amigos (local)

    public List<Card> list() {
        List<Card> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString("list", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Card c = new Card();
                c.id = o.optString("i", "");
                c.name = o.optString("n", "");
                JSONObject f = o.optJSONObject("f");
                if (f != null) {
                    Iterator<String> it = f.keys();
                    while (it.hasNext()) {
                        String key = it.next();
                        c.items.put(key, f.optString(key, ""));
                    }
                }
                if (!c.id.isEmpty() && !c.name.isEmpty()) {
                    out.add(c);
                }
            }
        } catch (JSONException e) {
            // datos dañados: lista vacía
        }
        return out;
    }

    public boolean has(String id) {
        for (Card c : list()) {
            if (c.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** Añade al amigo o, si ya estaba, actualiza sus datos. Devuelve true si es nuevo. */
    public boolean put(Card card) {
        List<Card> all = list();
        boolean isNew = true;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(card.id)) {
                all.set(i, card);
                isNew = false;
            }
        }
        if (isNew) {
            all.add(card);
        }
        save(all);
        return isNew;
    }

    public void remove(String id) {
        List<Card> all = list();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).id.equals(id)) {
                all.remove(i);
            }
        }
        save(all);
    }

    private void save(List<Card> all) {
        try {
            JSONArray arr = new JSONArray();
            for (Card c : all) {
                JSONObject f = new JSONObject();
                for (Map.Entry<String, String> e : c.items.entrySet()) {
                    f.put(e.getKey(), e.getValue());
                }
                JSONObject o = new JSONObject();
                o.put("i", c.id);
                o.put("n", c.name);
                o.put("f", f);
                arr.put(o);
            }
            sp.edit().putString("list", arr.toString()).apply();
        } catch (JSONException e) {
            // no debería ocurrir con cadenas
        }
    }
}
