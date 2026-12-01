package es.ugr.npi.etsiit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Lógica pura (sin Android) de "mi horario".
 *
 * Cada asignatura tiene dos niveles de grupo:
 *  - GRUPO DE TEORÍA ("track" en los datos): en 3º CSI hay dos, A (mañana) y B (tarde);
 *    en 4º CSI hay uno solo y no se elige.
 *  - SUBGRUPO DE PRÁCTICAS: dentro del grupo de teoría (A1, A2, A3 en el de mañana; B1, B2 en el de tarde).
 *
 * El usuario elige primero el grupo de teoría y luego, dentro de él, su subgrupo de prácticas.
 * Lo que no ha elegido todavía no filtra: se enseñan todas las clases de esa asignatura.
 */
final class MySchedule {
    private MySchedule() {
    }

    /** true si la clase pertenece al horario del usuario. */
    static boolean isMine(Content.Lesson l, Set<String> subjects, Map<String, String> theory,
                          Map<String, String> subgroups) {
        if (l == null || !subjects.contains(l.subject)) {
            return false;
        }
        String track = value(theory, l.subject);
        String sub = value(subgroups, l.subject);
        boolean hasTracks = l.track != null && !l.track.isEmpty();
        if (hasTracks) {
            // Un subgrupo que no es del grupo de teoría elegido (A2 con grupo B) no cuenta.
            if (!track.isEmpty() && !sub.isEmpty() && !sub.startsWith(track)) {
                sub = "";
            }
            // Sin grupo de teoría elegido, se deduce del subgrupo (A2 -> grupo A).
            if (track.isEmpty() && !sub.isEmpty()) {
                track = sub.substring(0, 1);
            }
            if (!track.isEmpty() && !track.equals(l.track)) {
                return false;
            }
        }
        if (l.group == null || l.group.isEmpty()) {
            return true; // teoría
        }
        return sub.isEmpty() || l.group.equals(sub);
    }

    private static String value(Map<String, String> map, String key) {
        String v = map == null ? null : map.get(key);
        return v == null ? "" : v;
    }

    /** Clases del usuario en un cuatrimestre (0 = todos), ordenadas por día y hora. */
    static List<Content.Lesson> forTerm(List<Content.Lesson> all, Set<String> subjects,
                                        Map<String, String> theory, Map<String, String> subgroups,
                                        int term) {
        List<Content.Lesson> out = new ArrayList<>();
        for (Content.Lesson l : all) {
            if ((term == 0 || l.term == term) && isMine(l, subjects, theory, subgroups)) {
                out.add(l);
            }
        }
        Collections.sort(out, new Comparator<Content.Lesson>() {
            @Override
            public int compare(Content.Lesson a, Content.Lesson b) {
                if (a.day != b.day) {
                    return a.day - b.day;
                }
                return a.start - b.start;
            }
        });
        return out;
    }

    /** Siguiente clase del usuario a partir de un día (1 = lunes) y unos minutos desde las 00:00. */
    static Content.Lesson next(List<Content.Lesson> all, Set<String> subjects,
                               Map<String, String> theory, Map<String, String> subgroups,
                               int nowDay, int nowMinutes) {
        Content.Lesson best = null;
        int bestKey = Integer.MAX_VALUE;
        for (Content.Lesson l : all) {
            if (!isMine(l, subjects, theory, subgroups)) {
                continue;
            }
            int dayDiff = (l.day - nowDay + 7) % 7;
            if (dayDiff == 0 && l.end <= nowMinutes) {
                dayDiff = 7; // ya ha terminado hoy: la próxima es la semana que viene
            }
            int key = dayDiff * 1440 + l.start;
            if (key < bestKey) {
                bestKey = key;
                best = l;
            }
        }
        return best;
    }

    /** Grupos de teoría entre los que hay que elegir (A, B). Vacío si la asignatura tiene uno solo. */
    static List<String> tracksOf(List<Content.Lesson> all, String subjectId) {
        TreeSet<String> set = new TreeSet<>();
        for (Content.Lesson l : all) {
            if (subjectId.equals(l.subject) && l.track != null && !l.track.isEmpty()) {
                set.add(l.track);
            }
        }
        return new ArrayList<>(set);
    }

    /**
     * Subgrupos de prácticas de una asignatura (A1, A2, ...). Con un grupo de teoría ("A"), solo los
     * de ese grupo; con "" se devuelven todos.
     */
    static List<String> subgroupsOf(List<Content.Lesson> all, String subjectId, String track) {
        TreeSet<String> set = new TreeSet<>();
        for (Content.Lesson l : all) {
            if (!subjectId.equals(l.subject) || l.group == null || l.group.isEmpty()) {
                continue;
            }
            if (track == null || track.isEmpty() || l.track == null || l.track.isEmpty()
                    || track.equals(l.track)) {
                set.add(l.group);
            }
        }
        return new ArrayList<>(set);
    }

    /** Cuatrimestre en curso según el mes (Calendar.MONTH, 0-11): septiembre-enero = 1, febrero-agosto = 2. */
    static int termForMonth(int month) {
        return (month >= java.util.Calendar.SEPTEMBER || month == java.util.Calendar.JANUARY) ? 1 : 2;
    }
}
