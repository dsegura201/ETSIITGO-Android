// Pruebas de "mi horario" (grupo de teoría A/B en 3º, subgrupo de prácticas dentro de él) con los datos reales de content.json.
// Ejecutar desde la raíz del proyecto (hace falta un android.jar solo para compilar Content; no se ejecuta nada de Android):
//   python3 -c "import json;d=json.load(open('app/src/main/assets/content.json'));open('/tmp/lessons.tsv','w').write('\n'.join('\t'.join(str(l.get(k,'')) for k in ('subject','day','start','end','group','track','term','room')) for l in d['timetable']))"
//   mkdir -p /tmp/st && javac -cp ANDROID_JAR -d /tmp/st app/src/main/java/es/ugr/npi/etsiit/{Content,MySchedule,TimeProvider}.java tools/ScheduleTest.java
//   java -cp /tmp/st es.ugr.npi.etsiit.ScheduleTest /tmp/lessons.tsv
package es.ugr.npi.etsiit;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;

public class ScheduleTest {
    static int checks, failures;
    static void check(boolean ok, String msg) { checks++; if (!ok) { failures++; System.out.println("FAIL: " + msg); } }

    static List<Content.Lesson> all = new ArrayList<>();

    static Set<String> set(String... s) { return new HashSet<>(Arrays.asList(s)); }
    static Map<String, String> sub(String... kv) { Map<String, String> m = new HashMap<>(); for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]); return m; }
    static int min(String hhmm) { String[] p = hhmm.split(":"); return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]); }

    static Map<String, String> none = new HashMap<>();
    static List<Content.Lesson> mine(Set<String> subjects, Map<String, String> sg, int term) { return MySchedule.forTerm(all, subjects, none, sg, term); }
    static List<Content.Lesson> mine(Set<String> subjects, Map<String, String> th, Map<String, String> sg, int term) { return MySchedule.forTerm(all, subjects, th, sg, term); }

    static boolean overlaps(List<Content.Lesson> ls) {
        for (int i = 0; i < ls.size(); i++) for (int j = i + 1; j < ls.size(); j++) {
            Content.Lesson a = ls.get(i), b = ls.get(j);
            if (a.day == b.day && a.start < b.end && b.start < a.end) return true;
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        for (String line : Files.readAllLines(Paths.get(args[0]))) {
            if (line.trim().isEmpty()) continue;
            String[] f = line.split("\t", -1);
            Content.Lesson l = new Content.Lesson();
            l.subject = f[0]; l.day = Integer.parseInt(f[1]); l.start = min(f[2]); l.end = min(f[3]);
            l.group = f[4]; l.track = f[5]; l.term = Integer.parseInt(f[6]); l.room = f[7];
            all.add(l);
        }
        check(all.size() == 752, "752 clases cargadas (47 de NPI/PL/VC/3º CSI + 705 del resto del GII), hay " + all.size());

        // La teoría es común: ninguna clase de teoría tiene grupo, ninguna práctica carece de él
        int theory = 0, practice = 0;
        for (Content.Lesson l : all) { if (l.group.isEmpty()) theory++; else practice++; }
        check(theory == 286 && practice == 466, "286 teorías y 466 prácticas (13/34 de las asignaturas originales), hay " + theory + "/" + practice);

        // Subgrupos disponibles
        check(MySchedule.subgroupsOf(all, "npi", "").equals(Arrays.asList("A1", "A2", "A3")), "npi -> A1..A3");
        check(MySchedule.subgroupsOf(all, "aa", "").equals(Arrays.asList("A1", "A2", "A3", "B1", "B2")), "aa -> A1..A3,B1,B2");
        check(MySchedule.subgroupsOf(all, "no_existe", "").isEmpty(), "asignatura desconocida -> vacío");

        // Sin subgrupo elegido: se enseña todo de las asignaturas elegidas, y nada de las demás
        List<Content.Lesson> r = mine(set("npi"), sub(), 0);
        check(r.size() == 4, "npi sin subgrupo: teoría + 3 prácticas = 4, hay " + r.size());
        for (Content.Lesson l : r) check(l.subject.equals("npi"), "solo npi");
        check(mine(set(), sub(), 0).isEmpty(), "sin asignaturas -> vacío");
        check(mine(set("npi"), null, 0).size() == 4, "mapa de subgrupos nulo no falla");

        // 4º: teoría común + solo mi subgrupo
        r = mine(set("npi"), sub("npi", "A2"), 0);
        check(r.size() == 2, "npi A2: teoría + práctica A2, hay " + r.size());
        int th = 0, pr = 0;
        for (Content.Lesson l : r) { if (l.group.isEmpty()) th++; else if (l.group.equals("A2")) pr++; }
        check(th == 1 && pr == 1, "npi A2: 1 teoría y la práctica A2");

        // 3º: el turno de la teoría sale del subgrupo (A2 -> turno A; B1 -> turno B)
        r = mine(set("aa"), sub("aa", "A2"), 0);
        check(r.size() == 2, "aa A2: práctica A2 + teoría del turno A, hay " + r.size());
        for (Content.Lesson l : r) check(l.track.equals("A"), "aa A2: todo del turno A");
        r = mine(set("aa"), sub("aa", "B1"), 0);
        check(r.size() == 2, "aa B1: práctica B1 + teoría del turno B, hay " + r.size());
        for (Content.Lesson l : r) check(l.track.equals("B"), "aa B1: todo del turno B");
        for (Content.Lesson l : r) if (l.group.isEmpty()) check(l.start == min("17:30"), "teoría de la tarde a las 17:30");

        // 4º: el mismo nº de subgrupo en NPI, PL y VC no se solapa (3 teorías + 3 prácticas, ordenado)
        for (int n3 = 1; n3 <= 3; n3++) {
            String g = "A" + n3;
            r = mine(set("npi", "pl", "vc"), sub("npi", g, "pl", g, "vc", g), 1);
            check(r.size() == 6, "4º " + g + " en las tres: 6 clases, hay " + r.size());
            check(!overlaps(r), "4º " + g + " en las tres sin solapes");
            for (int i = 1; i < r.size(); i++) check(r.get(i - 1).day < r.get(i).day || (r.get(i - 1).day == r.get(i).day && r.get(i - 1).start <= r.get(i).start), "ordenado por día y hora");
        }
        // Y mezclar subgrupos sí puede solaparse (NPI A3, PL A1, VC A2 coinciden el viernes 08:30): el test lo detecta
        check(overlaps(mine(set("npi", "pl", "vc"), sub("npi", "A3", "pl", "A1", "vc", "A2"), 1)), "NPI A3 + PL A1 + VC A2 coinciden el viernes a las 08:30");

        // Propiedad con los datos reales: el mismo nº de subgrupo en las 5 de 3º no se solapa
        String[] t2 = {"aa", "mh", "mac", "ic", "tsi"};
        for (String track : new String[]{"A", "B"}) {
            int groups = track.equals("A") ? 3 : 2;
            for (int n = 1; n <= groups; n++) {
                Map<String, String> sg = new HashMap<>();
                for (String s : t2) sg.put(s, track + n);
                r = mine(set(t2), sg, 2);
                check(!overlaps(r), "3º " + track + n + " sin solapes (" + r.size() + " clases)");
                check(r.size() == 10, "3º " + track + n + ": 5 prácticas + 5 teorías = 10, hay " + r.size());
            }
        }

        // Filtro por cuatrimestre
        check(mine(set("npi", "aa"), sub(), 1).size() == 4, "cuatrimestre 1 solo npi");
        check(mine(set("npi", "aa"), sub(), 2).size() == 7, "cuatrimestre 2 solo aa (7 clases)");
        check(mine(set("npi", "aa"), sub(), 0).size() == 11, "cuatrimestre 0 = todos");

        // Próxima clase (npi A2: teoría jueves 08:30-10:30, práctica jueves 10:30-12:30)
        Set<String> npi = set("npi"); Map<String, String> a2 = sub("npi", "A2");
        Content.Lesson n = MySchedule.next(all, npi, none, a2, 4, min("09:00"));
        check(n != null && n.group.isEmpty() && n.start == min("08:30"), "jueves 09:00: la teoría en curso");
        n = MySchedule.next(all, npi, none, a2, 4, min("10:45"));
        check(n != null && n.group.equals("A2"), "jueves 10:45: la práctica A2 en curso");
        n = MySchedule.next(all, npi, none, a2, 4, min("12:45"));
        check(n != null && n.group.isEmpty() && n.day == 4, "jueves 12:45: la teoría de la semana siguiente (misma fecha, +7)");
        n = MySchedule.next(all, npi, none, a2, 1, min("10:00"));
        check(n != null && n.day == 4 && n.group.isEmpty(), "lunes: la próxima es la teoría del jueves");
        n = MySchedule.next(all, npi, none, sub("npi", "A3"), 4, min("10:45"));
        check(n != null && n.day == 5 && n.group.equals("A3"), "A3 el jueves 10:45: viernes 08:30 su práctica A3, no la A2 de hoy");
        check(MySchedule.next(all, set(), none, sub(), 1, 0) == null, "sin asignaturas -> null");


        // Grupos de teoría: 4º no tiene turnos, 3º tiene A (mañana) y B (tarde)
        check(MySchedule.tracksOf(all, "npi").isEmpty(), "npi: un solo grupo de teoría, no se elige");
        check(MySchedule.tracksOf(all, "aa").equals(Arrays.asList("A", "B")), "aa -> grupos de teoría A y B");
        check(MySchedule.tracksOf(all, "no_existe").isEmpty(), "tracksOf desconocida -> vacío");
        check(MySchedule.subgroupsOf(all, "aa", "A").equals(Arrays.asList("A1", "A2", "A3")), "aa grupo A -> A1..A3");
        check(MySchedule.subgroupsOf(all, "aa", "B").equals(Arrays.asList("B1", "B2")), "aa grupo B -> B1, B2");
        check(MySchedule.subgroupsOf(all, "npi", "A").equals(Arrays.asList("A1", "A2", "A3")), "npi (sin turnos) con A -> A1..A3");
        for (String id : new String[]{"aa", "mh", "mac", "ic", "tsi"}) {
            check(MySchedule.tracksOf(all, id).equals(Arrays.asList("A", "B")), id + ": turnos A y B");
            check(MySchedule.subgroupsOf(all, id, "A").size() == 3 && MySchedule.subgroupsOf(all, id, "B").size() == 2, id + ": 3 subgrupos de mañana y 2 de tarde");
        }

        // Elegir solo el grupo de teoría: toda la teoría y todas las prácticas de ese turno
        r = mine(set("aa"), sub("aa", "A"), sub(), 0);
        check(r.size() == 4, "aa grupo A sin subgrupo: teoría + 3 prácticas = 4, hay " + r.size());
        for (Content.Lesson l : r) check(l.track.equals("A"), "aa grupo A: nada del turno B");
        r = mine(set("aa"), sub("aa", "B"), sub(), 0);
        check(r.size() == 3, "aa grupo B sin subgrupo: teoría + 2 prácticas = 3, hay " + r.size());
        for (Content.Lesson l : r) check(l.track.equals("B"), "aa grupo B: nada del turno A");

        // Grupo de teoría + subgrupo de ese grupo
        r = mine(set("aa"), sub("aa", "B"), sub("aa", "B2"), 0);
        check(r.size() == 2, "aa B + B2: teoría y práctica B2, hay " + r.size());
        for (Content.Lesson l : r) check(l.track.equals("B") && (l.group.isEmpty() || l.group.equals("B2")), "aa B + B2: solo B / B2");

        // Subgrupo que no es del grupo de teoría (dato antiguo A2 con grupo B): se ignora y se ve todo el turno B
        r = mine(set("aa"), sub("aa", "B"), sub("aa", "A2"), 0);
        check(r.size() == 3, "aa B con subgrupo A2 obsoleto: se ve el turno B entero, hay " + r.size());
        for (Content.Lesson l : r) check(l.track.equals("B"), "subgrupo obsoleto no mete clases del turno A");

        // 4º con un grupo de teoría guardado por error: no filtra (no tiene turnos)
        check(mine(set("npi"), sub("npi", "B"), sub("npi", "A2"), 0).size() == 2, "npi ignora el grupo de teoría y usa A2");

        // Mezcla de teoría A en una asignatura y B en otra
        r = mine(set("aa", "mh"), sub("aa", "A", "mh", "B"), sub("aa", "A1", "mh", "B1"), 2);
        check(r.size() == 4, "aa A1 + mh B1: 2 + 2 clases, hay " + r.size());
        for (Content.Lesson l : r) check(l.track.equals(l.subject.equals("aa") ? "A" : "B"), "cada asignatura en su turno");

        // Próxima clase con grupo de teoría B (aa B2): solo cuentan las clases del turno B
        Content.Lesson nb = MySchedule.next(all, set("aa"), sub("aa", "B"), sub("aa", "B2"), 1, 0);
        check(nb != null && nb.track.equals("B") && (nb.group.isEmpty() || nb.group.equals("B2")), "next aa B2: del turno B");
        check(nb != null && nb.start >= min("15:30"), "next aa B2: por la tarde");

        // Metaheurísticas (MH), según el PDF: A (mañana) con A1, A2, A3; B (tarde) con B1, B2
        check(MySchedule.tracksOf(all, "mh").equals(Arrays.asList("A", "B")), "mh: grupos A y B");
        check(MySchedule.subgroupsOf(all, "mh", "A").equals(Arrays.asList("A1", "A2", "A3")), "mh A -> A1, A2, A3");
        check(MySchedule.subgroupsOf(all, "mh", "B").equals(Arrays.asList("B1", "B2")), "mh B -> B1, B2");
        r = mine(set("mh"), sub("mh", "A"), sub("mh", "A1"), 2);
        check(r.size() == 2, "mh A + A1: teoría y práctica A1, hay " + r.size());
        check(r.get(0).day == 4 && r.get(0).start == min("11:30") && r.get(0).group.isEmpty(), "mh A: teoría jueves 11:30");
        check(r.get(1).day == 5 && r.get(1).start == min("09:30") && r.get(1).group.equals("A1"), "mh A1: práctica viernes 09:30");
        r = mine(set("mh"), sub("mh", "B"), sub("mh", "B2"), 2);
        check(r.size() == 2 && r.get(0).day == 1 && r.get(0).start == min("15:30") && r.get(0).group.equals("B2")
                && r.get(1).day == 1 && r.get(1).start == min("17:30") && r.get(1).group.isEmpty(), "mh B + B2: lunes 15:30 práctica y 17:30 teoría");

        // Cuatrimestre según el mes
        check(MySchedule.termForMonth(Calendar.SEPTEMBER) == 1 && MySchedule.termForMonth(Calendar.OCTOBER) == 1
                && MySchedule.termForMonth(Calendar.DECEMBER) == 1 && MySchedule.termForMonth(Calendar.JANUARY) == 1, "sep-ene = 1");
        check(MySchedule.termForMonth(Calendar.FEBRUARY) == 2 && MySchedule.termForMonth(Calendar.JUNE) == 2
                && MySchedule.termForMonth(Calendar.AUGUST) == 2, "feb-ago = 2");

        System.out.println(checks + " comprobaciones, " + failures + " fallos");
        System.exit(failures == 0 ? 0 : 1);
    }
}
