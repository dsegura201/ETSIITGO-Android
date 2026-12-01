package es.ugr.npi.etsiit;

/**
 * Usuarios de la DEMO: María y Antonio, con sus datos personales ya rellenados.
 * Al registrarse como uno de ellos el perfil se rellena con estos datos y el QR personal es fijo
 * (mismo identificador siempre). Sirve para enseñar el flujo de «añadir amigo» con un solo móvil.
 */
final class DemoUsers {
    static final String MARIA = "maria";
    static final String ANTONIO = "antonio";

    /** Retraso con el que, en el móvil de quien enseña su QR, «el otro» lo escanea (ms). */
    static final long SCANNED_DELAY_MS = 5000;
    /** Retraso con el que, en el móvil de quien escanea, el otro le acepta (ms). */
    static final long ACCEPTED_DELAY_MS = 3000;

    final String key;
    final String id;
    final String name;
    /** Pares {categoría, número de opción}; el orden y las claves son los de {@link Friends#KEYS}. */
    final String[][] favorites;
    /** Asignaturas con {id de asignatura, grupo de teoría ("" si no hay), subgrupo de prácticas}. */
    final String[][] subjects;

    private DemoUsers(String key, String id, String name, String[][] favorites, String[][] subjects) {
        this.key = key;
        this.id = id;
        this.name = name;
        this.favorites = favorites;
        this.subjects = subjects;
    }

    private static final DemoUsers MARIA_DATA = new DemoUsers(MARIA, "demomari", "María",
            new String[][]{{"color", "5"}, {"movie", "4"}, {"series", "4"}, {"music", "5"}, {"food", "5"},
                    {"sport", "4"}, {"hobby", "1"}, {"game", "1"}, {"book", "7"}, {"subject", "0"},
                    {"anime", "6"}, {"place", "2"}},
            new String[][]{{"npi", "", "A2"}, {"pl", "", "A1"}, {"vc", "", "A3"}});

    private static final DemoUsers ANTONIO_DATA = new DemoUsers(ANTONIO, "demoanto", "Antonio",
            new String[][]{{"color", "4"}, {"movie", "0"}, {"series", "0"}, {"music", "1"}, {"food", "0"},
                    {"sport", "0"}, {"hobby", "0"}, {"game", "6"}, {"book", "3"}, {"subject", "3"},
                    {"anime", "1"}, {"place", "0"}},
            new String[][]{{"npi", "", "A3"}, {"aa", "A", "A1"}, {"mh", "A", "A2"}});

    /** El usuario de demo con esa clave, o null si no es de la demo. */
    static DemoUsers get(String key) {
        if (MARIA.equals(key)) {
            return MARIA_DATA;
        }
        if (ANTONIO.equals(key)) {
            return ANTONIO_DATA;
        }
        return null;
    }

    /** El otro usuario de la demo (María <-> Antonio). */
    DemoUsers other() {
        return this == MARIA_DATA ? ANTONIO_DATA : MARIA_DATA;
    }

    /** Su tarjeta de amigo, tal como sale en su QR (sin código de emparejamiento). */
    Friends.Card card() {
        Friends.Card c = new Friends.Card();
        c.id = id;
        c.name = name;
        for (String[] kv : favorites) {
            c.items.put(kv[0], kv[1]);
        }
        return c;
    }
}
