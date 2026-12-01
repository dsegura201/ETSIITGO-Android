package es.ugr.npi.etsiit;

import java.util.*;

/** Prueba de RoutePlanner (Dijkstra). Desde la raíz del proyecto:
 *  javac -d /tmp/rt app/src/main/java/es/ugr/npi/etsiit/RoutePlanner.java tools/RouteTest.java && java -cp /tmp/rt es.ugr.npi.etsiit.RouteTest */
public class RouteTest {
    static int fails = 0, checks = 0;

    static final class L implements RoutePlanner.Link {
        final String f, t; final boolean s; final int c;
        L(String f, String t, boolean s, int c) { this.f = f; this.t = t; this.s = s; this.c = c; }
        public String from() { return f; }
        public String to() { return t; }
        public boolean isStairs() { return s; }
        public int cost() { return c; }
    }

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) { fails++; System.out.println("FALLO: " + name); }
    }

    static String path(List<L> p) {
        if (p == null) return "null";
        StringBuilder sb = new StringBuilder();
        for (L e : p) sb.append(e.f).append('>').append(e.t).append(' ');
        return sb.toString().trim();
    }

    public static void main(String[] args) {
        List<L> g = new ArrayList<>();
        // cafetería -(escalera)-> hall -> rellano1 (escalera) / rellano1 (ascensor, más largo) -> biblio
        g.add(new L("cafe", "hall", true, 1));
        g.add(new L("cafe", "ascensor0", false, 1));
        g.add(new L("ascensor0", "hall", false, 2));
        g.add(new L("hall", "rellano1", true, 1));
        g.add(new L("hall", "ascensor1", false, 2));
        g.add(new L("ascensor1", "rellano1", false, 1));
        g.add(new L("rellano1", "biblio", false, 1));
        g.add(new L("biblio", "rellano1", false, 1));

        check("normal", path(RoutePlanner.shortest(g, "cafe", "biblio", false)).equals("cafe>hall hall>rellano1 rellano1>biblio"));
        check("sin escaleras", path(RoutePlanner.shortest(g, "cafe", "biblio", true)).equals("cafe>ascensor0 ascensor0>hall hall>ascensor1 ascensor1>rellano1 rellano1>biblio"));
        check("mismo nodo", RoutePlanner.shortest(g, "hall", "hall", false).isEmpty());
        check("sin camino (dirigido)", RoutePlanner.shortest(g, "biblio", "cafe", false) == null);
        check("nodo desconocido", RoutePlanner.shortest(g, "cafe", "nada", false) == null);
        check("null", RoutePlanner.shortest(g, null, "hall", false) == null);
        // coste: dos caminos, gana el de menor coste total
        List<L> h = new ArrayList<>();
        h.add(new L("a", "b", false, 1)); h.add(new L("b", "d", false, 1));
        h.add(new L("a", "c", false, 1)); h.add(new L("c", "d", false, 5));
        check("coste", path(RoutePlanner.shortest(h, "a", "d", false)).equals("a>b b>d"));
        // ciclo no entra en bucle
        List<L> cyc = new ArrayList<>();
        cyc.add(new L("a", "b", false, 1)); cyc.add(new L("b", "a", false, 1)); cyc.add(new L("b", "c", false, 1));
        check("ciclo", path(RoutePlanner.shortest(cyc, "a", "c", false)).equals("a>b b>c"));
        // coste 0 o negativo se trata como 1
        List<L> z = new ArrayList<>();
        z.add(new L("a", "b", false, 0)); z.add(new L("b", "c", false, -3));
        check("coste minimo 1", path(RoutePlanner.shortest(z, "a", "c", false)).equals("a>b b>c"));
        System.out.println(checks + " comprobaciones, " + fails + " fallos");
        if (fails > 0) System.exit(1);
    }
}
