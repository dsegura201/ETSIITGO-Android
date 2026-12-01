package es.ugr.npi.etsiit;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * Convierte una ruta por fotos (las listas de los .txt de la carpeta rutas, que están en content.json)
 * en pasos con foto, los mismos que usa la guía. Solo existen las rutas de esos archivos.
 */
final class GraphRoute {
    static final int OK = 0;
    /** No hay ruta por fotos hasta ese destino. */
    static final int NO_GRAPH = 1;
    /** No hay ningún camino desde el origen elegido. */
    static final int NO_PATH = 2;
    /** Solo hay camino con escaleras. */
    static final int NO_STEP_FREE = 3;

    int status;
    List<Content.Step> steps = new ArrayList<>();
    /** true si el origen era el propio destino. */
    boolean alreadyThere;

    private GraphRoute() {
    }

    static GraphRoute build(Context context, Content content, String originPlace, String destPlace,
                            boolean stepFree) {
        String originKey = photoOrigin(content, originPlace, destPlace);
        if (originKey == null) {
            GraphRoute none = new GraphRoute();
            none.status = NO_GRAPH;
            return none;
        }
        return fromPhotos(context, content, content.photoRoute(originKey, destPlace), destPlace);
    }

    /**
     * Origen con el que se usa la ruta por fotos: el elegido si hay ruta desde él ("salida" = entrada de la
     * facultad) y, si no, el primer origen que tenga ruta. null si ese destino no tiene rutas por fotos.
     */
    static String photoOrigin(Content content, String originPlace, String destPlace) {
        List<String> origins = content.photoOrigins(destPlace);
        if (origins.isEmpty()) {
            return null;
        }
        String key = originPlace == null || originPlace.isEmpty() ? "salida" : originPlace;
        return origins.contains(key) ? key : origins.get(0);
    }

    /** Una foto = un paso: las fotos ya llevan la flecha azul, así que el texto solo lo recuerda. */
    private static GraphRoute fromPhotos(Context context, Content content, Content.PhotoRoute route,
                                         String destPlace) {
        GraphRoute result = new GraphRoute();
        result.status = OK;
        Content.Place place = content.place(destPlace);
        String placeName = place == null ? "" : Content.text(context, place.name);
        for (int i = 0; i < route.photos.size(); i++) {
            Content.Step s = new Content.Step();
            s.photo = route.photos.get(i);
            boolean last = i == route.photos.size() - 1;
            s.plain = last ? context.getString(R.string.route_follow_arrow_last, placeName)
                    : context.getString(R.string.route_follow_arrow);
            result.steps.add(s);
        }
        return result;
    }
}
