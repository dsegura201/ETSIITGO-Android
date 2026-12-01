package es.ugr.npi.etsiit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Camino más corto entre dos nodos del mapa interior (algoritmo de Dijkstra).
 * No usa nada de Android para poder probarlo con una prueba normal de Java (tools/RouteTest.java).
 *
 * Las conexiones son dirigidas: A -> B no implica B -> A. Con la opción "sin escaleras" se
 * saltan las conexiones de tipo escalera.
 */
final class RoutePlanner {
    private RoutePlanner() {
    }

    /** Una conexión entre dos nodos. */
    interface Link {
        String from();

        String to();

        /** true si es una escalera (se evita en la variante sin escaleras). */
        boolean isStairs();

        /** Peso del tramo (mínimo 1). */
        int cost();
    }

    /**
     * @return las conexiones del camino en orden; lista vacía si el origen es el destino;
     *         null si no hay camino
     */
    static <E extends Link> List<E> shortest(Collection<E> links, String from, String to, boolean stepFree) {
        if (from == null || to == null) {
            return null;
        }
        if (from.equals(to)) {
            return new ArrayList<>();
        }
        Map<String, List<E>> out = new HashMap<>();
        for (E e : links) {
            if (stepFree && e.isStairs()) {
                continue;
            }
            List<E> list = out.get(e.from());
            if (list == null) {
                list = new ArrayList<>();
                out.put(e.from(), list);
            }
            list.add(e);
        }

        final Map<String, Integer> dist = new HashMap<>();
        Map<String, E> via = new HashMap<>();
        PriorityQueue<String> queue = new PriorityQueue<>(11,
                (a, b) -> Integer.compare(dist.get(a), dist.get(b)));
        dist.put(from, 0);
        queue.add(from);
        java.util.Set<String> done = new java.util.HashSet<>();
        while (!queue.isEmpty()) {
            String node = queue.poll();
            if (!done.add(node)) {
                continue;
            }
            if (node.equals(to)) {
                break;
            }
            List<E> next = out.get(node);
            if (next == null) {
                continue;
            }
            for (E e : next) {
                int d = dist.get(node) + Math.max(1, e.cost());
                Integer old = dist.get(e.to());
                if (old == null || d < old) {
                    dist.put(e.to(), d);
                    via.put(e.to(), e);
                    queue.add(e.to());
                }
            }
        }
        if (!via.containsKey(to)) {
            return null;
        }
        List<E> path = new ArrayList<>();
        String at = to;
        while (!at.equals(from)) {
            E e = via.get(at);
            path.add(e);
            at = e.from();
        }
        Collections.reverse(path);
        return path;
    }
}
