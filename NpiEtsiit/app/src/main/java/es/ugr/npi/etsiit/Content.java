package es.ugr.npi.etsiit;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Todo el contenido de la aplicación (lugares, rutas con fotos, horarios, profesores...)
 * se lee de un único fichero: assets/content.json. Así el equipo puede ampliar o corregir
 * datos sin tocar código. Los textos van en español e inglés: {"es": "...", "en": "..."}.
 */
public final class Content {
    private static final String TAG = "Content";
    private static Content instance;

    // ------------------------------------------------------------------ Modelos de datos

    public static final class Floor {
        public int id;
        public String drawable;
        public JSONObject name;
    }

    /** Un lugar: aula, servicio, despacho... */
    public static final class Place {
        public String id;
        public String type;
        public int floor;
        public boolean stepFree;
        public String keywords = "";
        /** true: no sale en la lista "Ir a un lugar" (sigue existiendo para horarios, despachos y servicios). */
        public boolean hidden;
        public JSONObject name;
        public JSONObject info;
    }

    /** Un paso de una ruta: foto + texto + zona resaltada (puerta, escalera...). */
    public static final class Step {
        public JSONObject text;
        public String photo;
        public boolean hasHighlight;
        /** Zona resaltada en coordenadas normalizadas (0..1) respecto a la foto. */
        public float x, y, w, h;
        public boolean circle;
        /** Texto ya compuesto (pasos generados desde el mapa interior sin texto propio). Tiene prioridad sobre {@link #text}. */
        public String plain;
    }

    /** Una ruta entre dos lugares, como lista de fotos en orden. "from" "salida" = la entrada de la facultad. */
    public static final class PhotoRoute {
        public String from;
        public String to;
        public final List<String> photos = new ArrayList<>();
    }

    public static final class Route {
        public String id;
        public JSONObject title;
        public List<Step> steps = new ArrayList<>();
        /** Variante sin escaleras (movilidad reducida). Si está vacía se usa {@link #steps}. */
        public List<Step> stepsStepFree = new ArrayList<>();
    }

    /** Una forma de llegar a la facultad desde fuera (autobús, metro...). */
    public static final class Outside {
        public String id;
        public String emoji;
        public String walkRoute;
        public JSONObject title;
        public JSONObject description;
        public JSONObject getOff;
    }

    public static final class TimeSlot {
        public int day;
        public int start;
        public int end;
    }

    public static final class Teacher {
        public String id;
        public String name;
        public String email;
        public String office;
        /** Código del despacho ("D26") para cuando el lugar no está en el mapa. */
        public String officeLabel;
        public List<TimeSlot> tutoring = new ArrayList<>();
    }

    /** Una clase en un aula, un día y una franja horaria. */
    public static final class Lesson {
        public String room;
        public int day;
        public int start;
        public int end;
        public String subject;
        /** Subgrupo de prácticas (A1, B2...). Vacío en la teoría, que es común. */
        public String group;
        public String teacher;
        /** Cuatrimestre: 1 o 2 (0 si no se indica). */
        public int term;
        /** Turno de teoría en 3º CSI ("A" mañana, "B" tarde); vacío si no hay turnos. */
        public String track;
    }

    public static final class Subject {
        public String id;
        public JSONObject name;
        /** Cuatrimestre en el que se imparte: 1 o 2 (0 si no se indica). */
        public int term;
        /** Curso del grado: 1 a 4 (0 si no se indica). */
        public int year;
    }

    public static final class EventItem {
        public String id;
        public String date;
        public String place;
        public JSONObject title;
        public JSONObject description;
    }

    /**
     * Eventos que aún no han pasado, ordenados por fecha. Un evento se muestra
     * durante todo su día y desaparece automáticamente a partir del día siguiente.
     */
    public List<EventItem> upcomingEvents() {
        Calendar c = Calendar.getInstance();
        String today = String.format(java.util.Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
        List<EventItem> out = new ArrayList<>();
        for (EventItem e : events) {
            String day = e.date == null || e.date.length() < 10 ? "" : e.date.substring(0, 10);
            if (day.isEmpty() || day.compareTo(today) >= 0) {
                out.add(e);
            }
        }
        Collections.sort(out, new Comparator<EventItem>() {
            @Override
            public int compare(EventItem a, EventItem b) {
                return a.date.compareTo(b.date);
            }
        });
        return out;
    }

    public static final class Service {
        public String id;
        public String place;
        public String url;
        public JSONObject name;
        public JSONObject info;
    }

    // ------------------------------------------------------------------ Datos cargados

    public double buildingLat;
    public double buildingLon;
    public double buildingRadius;
    public JSONObject buildingName;

    public final List<Floor> floors = new ArrayList<>();
    public final List<Place> places = new ArrayList<>();
    public final List<Route> routes = new ArrayList<>();
    public final List<Outside> outside = new ArrayList<>();
    /** Rutas dadas como lista de fotos en orden (con la flecha azul ya dibujada): tienen prioridad sobre el mapa. */
    public final List<PhotoRoute> photoRoutes = new ArrayList<>();
    public final List<Subject> subjects = new ArrayList<>();
    public final List<Teacher> teachers = new ArrayList<>();
    public final List<Lesson> lessons = new ArrayList<>();
    public final List<EventItem> events = new ArrayList<>();
    public final List<Service> services = new ArrayList<>();

    private final Map<String, Place> placeById = new HashMap<>();
    private final Map<String, Route> routeById = new HashMap<>();
    private final Map<String, Subject> subjectById = new HashMap<>();
    private final Map<String, Teacher> teacherById = new HashMap<>();

    /**
     * Devuelve el contenido (se carga una sola vez).
     * Devuelve null si el fichero no se puede leer; las pantallas deben avisar al usuario.
     */
    public static synchronized Content get(Context context) {
        if (instance == null) {
            try {
                instance = new Content(context.getApplicationContext());
            } catch (IOException | JSONException | RuntimeException e) {
                Log.e(TAG, "No se pudo cargar content.json", e);
                return null;
            }
        }
        return instance;
    }

    private Content(Context context) throws IOException, JSONException {
        JSONObject root = new JSONObject(readAsset(context, "content.json"));

        JSONObject b = root.getJSONObject("building");
        buildingLat = b.getDouble("lat");
        buildingLon = b.getDouble("lon");
        buildingRadius = b.optDouble("radiusMeters", 300);
        buildingName = b.optJSONObject("name");

        JSONArray arr = root.optJSONArray("floors");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Floor f = new Floor();
            f.id = o.getInt("id");
            f.drawable = o.getString("drawable");
            f.name = o.optJSONObject("name");
            floors.add(f);
        }

        arr = root.optJSONArray("places");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Place p = new Place();
            p.id = o.getString("id");
            p.type = o.optString("type", "place");
            p.floor = o.optInt("floor", 0);
            p.stepFree = o.optBoolean("stepFree", true);
            p.keywords = o.optString("keywords", "");
            p.hidden = o.optBoolean("hidden", false);
            p.name = o.optJSONObject("name");
            p.info = o.optJSONObject("info");
            places.add(p);
            placeById.put(p.id, p);
        }

        arr = root.optJSONArray("routes");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Route r = new Route();
            r.id = o.getString("id");
            r.title = o.optJSONObject("title");
            readSteps(o.optJSONArray("steps"), r.steps);
            readSteps(o.optJSONArray("stepsStepFree"), r.stepsStepFree);
            routes.add(r);
            routeById.put(r.id, r);
        }

        readGraph(root.optJSONObject("graph"));

        arr = root.optJSONArray("outside");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Outside x = new Outside();
            x.id = o.getString("id");
            x.emoji = o.optString("emoji", "");
            x.walkRoute = o.optString("walkRoute", "");
            x.title = o.optJSONObject("title");
            x.description = o.optJSONObject("description");
            x.getOff = o.optJSONObject("getOff");
            outside.add(x);
        }

        arr = root.optJSONArray("subjects");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Subject s = new Subject();
            s.id = o.getString("id");
            s.name = o.optJSONObject("name");
            s.term = o.optInt("term", 0);
            s.year = o.optInt("year", 0);
            subjects.add(s);
            subjectById.put(s.id, s);
        }

        arr = root.optJSONArray("teachers");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Teacher t = new Teacher();
            t.id = o.getString("id");
            t.name = o.optString("name", t.id);
            t.email = o.optString("email", "");
            t.office = o.optString("office", "");
            t.officeLabel = o.optString("officeLabel", "");
            JSONArray tut = o.optJSONArray("tutoring");
            for (int k = 0; tut != null && k < tut.length(); k++) {
                JSONObject s = tut.getJSONObject(k);
                TimeSlot slot = new TimeSlot();
                slot.day = s.getInt("day");
                slot.start = TimeProvider.parse(s.getString("start"));
                slot.end = TimeProvider.parse(s.getString("end"));
                t.tutoring.add(slot);
            }
            teachers.add(t);
            teacherById.put(t.id, t);
        }

        arr = root.optJSONArray("timetable");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Lesson l = new Lesson();
            l.room = o.getString("room");
            l.day = o.getInt("day");
            l.start = TimeProvider.parse(o.getString("start"));
            l.end = TimeProvider.parse(o.getString("end"));
            l.subject = o.getString("subject");
            l.group = o.optString("group", "");
            l.teacher = o.optString("teacher", "");
            l.term = o.optInt("term", 0);
            l.track = o.optString("track", "");
            lessons.add(l);
        }

        arr = root.optJSONArray("events");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            EventItem e = new EventItem();
            e.id = o.getString("id");
            e.date = o.optString("date", "");
            e.place = o.optString("place", "");
            e.title = o.optJSONObject("title");
            e.description = o.optJSONObject("description");
            events.add(e);
        }

        arr = root.optJSONArray("services");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Service s = new Service();
            s.id = o.getString("id");
            s.place = o.optString("place", "");
            s.url = o.optString("url", "");
            s.name = o.optJSONObject("name");
            s.info = o.optJSONObject("info");
            services.add(s);
        }
    }

    /** Lee el mapa interior ("graph" en content.json). Si falta, la app sigue con las rutas escritas a mano. */
    private void readGraph(JSONObject g) throws JSONException {
        if (g == null) {
            return;
        }
        JSONArray arr = g.optJSONArray("photoRoutes");
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            PhotoRoute r = new PhotoRoute();
            r.from = o.getString("from");
            r.to = o.getString("to");
            JSONArray photos = o.optJSONArray("photos");
            for (int k = 0; photos != null && k < photos.length(); k++) {
                r.photos.add(photos.getString(k));
            }
            if (!r.photos.isEmpty()) {
                photoRoutes.add(r);
            }
        }
    }

    /** true si hay rutas por fotos cargadas (las de los .txt de la carpeta rutas). */
    public boolean hasGraph() {
        return !photoRoutes.isEmpty();
    }

    /** Ruta por fotos de un lugar a otro, o null si no hay ninguna. */
    public PhotoRoute photoRoute(String from, String to) {
        for (PhotoRoute r : photoRoutes) {
            if (r.from.equals(from) && r.to.equals(to)) {
                return r;
            }
        }
        // Destinos por patrón: "aula:planta:desde-hasta" (todas las aulas de ese rango) y "despacho:planta".
        String[] want = roomOf(to);
        if (want == null) {
            return null;
        }
        for (PhotoRoute r : photoRoutes) {
            String[] p = r.to.split(":");
            if (!r.from.equals(from) || p.length < 2 || !p[0].equals(want[0]) || !p[1].equals(want[1])) {
                continue;
            }
            if (p.length < 3 || want[2].isEmpty()) {
                return r;
            }
            String[] range = p[2].split("-");
            int n = Integer.parseInt(want[2]);
            if (n >= Integer.parseInt(range[0]) && n <= Integer.parseInt(range[1])) {
                return r;
            }
        }
        return null;
    }

    /** Orígenes (en orden) desde los que hay una ruta por fotos hasta ese lugar. "salida" = entrada de la facultad. */
    public List<String> photoOrigins(String to) {
        List<String> out = new ArrayList<>();
        for (PhotoRoute r : photoRoutes) {
            if (!out.contains(r.from) && photoRoute(r.from, to) != null) {
                out.add(r.from);
            }
        }
        return out;
    }

    /**
     * Tipo, planta y número de un lugar según su id: aula_2_3 -> {aula,2,3}; aulas_0 -> {aula,0,""} (cualquier aula
     * de esa planta); despacho_2_10 y despachos_3 -> {despacho,planta,""}. Otros lugares: null.
     */
    private static String[] roomOf(String placeId) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("aula_(\\d+)_(\\d+)").matcher(placeId);
        if (m.matches()) {
            return new String[]{"aula", m.group(1), m.group(2)};
        }
        m = java.util.regex.Pattern.compile("despachos_(\\d+)").matcher(placeId);
        if (m.matches()) {
            return new String[]{"despacho", m.group(1), ""};
        }
        m = java.util.regex.Pattern.compile("despacho_(\\d+)_(\\d+)").matcher(placeId);
        if (m.matches()) {
            return new String[]{"despacho", m.group(1), ""};
        }
        return null;
    }

    /** Usa la zona de despachos de la planta como destino de la guía. */
    String officeFloorDestination(String placeId) {
        if (placeId == null) {
            return null;
        }
        java.util.regex.Matcher office = java.util.regex.Pattern
                .compile("(?:despacho_(\\d+)_\\d+|(\\d+)\\.\\d+)").matcher(placeId);
        if (office.matches()) {
            String floor = office.group(1) != null ? office.group(1) : office.group(2);
            String destination = "despachos_" + floor;
            if (place(destination) != null) {
                return destination;
            }
        }
        return placeId;
    }

    /** Texto de un paso: el compuesto (si lo hay) o el del idioma actual. */
    public static String stepText(Context context, Step step) {
        return step.plain != null ? step.plain : text(context, step.text);
    }

    private static void readSteps(JSONArray arr, List<Step> out) throws JSONException {
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Step s = new Step();
            s.text = o.optJSONObject("text");
            s.photo = o.optString("photo", "");
            JSONObject h = o.optJSONObject("highlight");
            if (h != null) {
                s.hasHighlight = true;
                s.x = (float) h.getDouble("x");
                s.y = (float) h.getDouble("y");
                s.w = (float) h.getDouble("w");
                s.h = (float) h.getDouble("h");
                s.circle = "circle".equals(h.optString("shape", "rect"));
            }
            out.add(s);
        }
    }

    private static String readAsset(Context context, String name) throws IOException {
        try (InputStream in = context.getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    // ------------------------------------------------------------------ Textos localizados

    /** Elige el texto en el idioma activo de la app (español o inglés; inglés por defecto). */
    public static String text(Context context, JSONObject o) {
        if (o == null) {
            return "";
        }
        String lang = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        String s = o.optString("es".equals(lang) ? "es" : "en", "");
        if (s.isEmpty()) {
            s = o.optString("en", o.optString("es", ""));
        }
        return s;
    }

    // ------------------------------------------------------------------ Consultas

    public Place place(String id) {
        return id == null ? null : placeById.get(id);
    }

    public Route route(String id) {
        return id == null ? null : routeById.get(id);
    }

    public Subject subject(String id) {
        return id == null ? null : subjectById.get(id);
    }

    public Teacher teacher(String id) {
        return id == null ? null : teacherById.get(id);
    }

    public Outside outside(String id) {
        for (Outside o : outside) {
            if (o.id.equals(id)) {
                return o;
            }
        }
        return null;
    }

    public Floor floor(int id) {
        for (Floor f : floors) {
            if (f.id == id) {
                return f;
            }
        }
        return null;
    }

    /** Clases de un aula en un día, ordenadas por hora de inicio. */
    public List<Lesson> lessonsOn(String room, int day) {
        List<Lesson> out = new ArrayList<>();
        for (Lesson l : lessons) {
            if (l.room.equals(room) && l.day == day) {
                out.add(l);
            }
        }
        Collections.sort(out, new Comparator<Lesson>() {
            @Override
            public int compare(Lesson a, Lesson b) {
                return a.start - b.start;
            }
        });
        return out;
    }

    /** Clase que se está dando ahora mismo en el aula (o null). */
    public Lesson currentLesson(String room, TimeProvider.Now now) {
        for (Lesson l : lessonsOn(room, now.day)) {
            if (l.start <= now.minutes && now.minutes < l.end) {
                return l;
            }
        }
        return null;
    }

    /** Siguiente clase de hoy en el aula (o null). */
    public Lesson nextLesson(String room, TimeProvider.Now now) {
        for (Lesson l : lessonsOn(room, now.day)) {
            if (l.start > now.minutes) {
                return l;
            }
        }
        return null;
    }

    /**
     * Siguiente clase del usuario: sus asignaturas, su grupo de teoría y su subgrupo de prácticas
     * (ver {@link MySchedule}).
     */
    public Lesson nextLessonFor(Set<String> subjectIds, Map<String, String> theory,
                                Map<String, String> subgroups, TimeProvider.Now now) {
        return MySchedule.next(lessons, subjectIds, theory, subgroups, now.day, now.minutes);
    }

    /** Grupos de teoría de una asignatura (A, B). Vacío si solo hay uno y no se elige. */
    public List<String> tracksOf(String subjectId) {
        return MySchedule.tracksOf(lessons, subjectId);
    }

    /** Subgrupos de prácticas de una asignatura dentro de un grupo de teoría ("" = todos). */
    public List<String> subgroupsOf(String subjectId, String track) {
        return MySchedule.subgroupsOf(lessons, subjectId, track);
    }

    /** true si el profesor está ahora en horario de tutoría. */
    public boolean isTutoringNow(Teacher t, TimeProvider.Now now) {
        for (TimeSlot s : t.tutoring) {
            if (s.day == now.day && s.start <= now.minutes && now.minutes < s.end) {
                return true;
            }
        }
        return false;
    }
}
