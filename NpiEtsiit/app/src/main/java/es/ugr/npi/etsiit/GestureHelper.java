package es.ugr.npi.etsiit;

import android.content.Context;
import android.gesture.Gesture;
import android.gesture.GestureLibraries;
import android.gesture.GestureLibrary;
import android.gesture.GesturePoint;
import android.gesture.GestureStore;
import android.gesture.GestureStroke;
import android.gesture.Prediction;

import java.util.ArrayList;

/**
 * GESTO PERSONALIZADO de la aplicación: dibujar un círculo en la pantalla principal
 * lleva al usuario a su siguiente clase.
 *
 * Funciona con la biblioteca de gestos de Android (GestureLibrary / GestureOverlayView),
 * la misma que se explica en el tutorial de Multitouch de la asignatura:
 *
 *  1) Si existe el fichero res/raw/gestures (grabado con la app "Gesture Builder" del SDK),
 *     se usa esa biblioteca. Basta con grabar un gesto llamado "circle" y copiarlo ahí.
 *  2) Si no existe, se genera por código una biblioteca con círculos sintéticos
 *     (varios puntos de inicio y ambos sentidos), de modo que la app funciona sin grabar nada.
 *
 * Además de la predicción de la biblioteca se comprueba la geometría del trazo
 * (giro total cercano a una vuelta completa y trazo casi cerrado) para evitar falsos positivos
 * con cualquier curva.
 */
public final class GestureHelper {
    public static final String GESTURE_CIRCLE = "circle";

    /** Puntuación mínima de la biblioteca para aceptar el gesto. */
    private static final double MIN_SCORE = 1.0;
    /** Giro acumulado mínimo (radianes) para considerarlo una vuelta casi completa (~290°). */
    private static final double MIN_TURN = 5.0;

    private GestureHelper() {
    }

    /** Carga la biblioteca de gestos (grabada o sintética). */
    public static GestureLibrary load(Context context) {
        int resId = context.getResources().getIdentifier("gestures", "raw", context.getPackageName());
        if (resId != 0) {
            GestureLibrary recorded = GestureLibraries.fromRawResource(context, resId);
            if (recorded.load()) {
                return recorded;
            }
        }
        return buildSyntheticLibrary();
    }

    /** Biblioteca en memoria con círculos generados matemáticamente. */
    private static GestureLibrary buildSyntheticLibrary() {
        GestureLibrary lib = new MemoryLibrary();
        lib.setSequenceType(GestureStore.SEQUENCE_INVARIANT);
        final int samples = 40;
        for (int startStep = 0; startStep < 8; startStep++) {
            for (int dir = -1; dir <= 1; dir += 2) {
                double startAngle = startStep * Math.PI / 4.0;
                ArrayList<GesturePoint> pts = new ArrayList<>();
                for (int i = 0; i <= samples; i++) {
                    double a = startAngle + dir * 2 * Math.PI * i / samples;
                    pts.add(new GesturePoint((float) (300 + 150 * Math.cos(a)),
                            (float) (300 + 150 * Math.sin(a)), i * 15L));
                }
                Gesture g = new Gesture();
                g.addStroke(new GestureStroke(pts));
                lib.addGesture(GESTURE_CIRCLE, g);
            }
        }
        return lib;
    }

    /** true si el trazo del usuario es un círculo (según la biblioteca y según su geometría). */
    public static boolean isCircle(GestureLibrary lib, Gesture gesture) {
        ArrayList<Prediction> predictions = lib.recognize(gesture);
        if (predictions.isEmpty()) {
            return false;
        }
        Prediction best = predictions.get(0);
        if (!GESTURE_CIRCLE.equals(best.name) || best.score < MIN_SCORE) {
            return false;
        }
        return looksClosedAndRound(gesture);
    }

    /** Comprobación geométrica: un solo trazo, casi cerrado y que gira cerca de 360°. */
    private static boolean looksClosedAndRound(Gesture gesture) {
        if (gesture.getStrokesCount() < 1) {
            return false;
        }
        float[] p = gesture.getStrokes().get(0).points; // x0, y0, x1, y1, ...
        int n = p.length / 2;
        if (n < 8) {
            return false;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            minX = Math.min(minX, p[2 * i]);
            maxX = Math.max(maxX, p[2 * i]);
            minY = Math.min(minY, p[2 * i + 1]);
            maxY = Math.max(maxY, p[2 * i + 1]);
        }
        float w = maxX - minX;
        float h = maxY - minY;
        float size = Math.max(w, h);
        if (size < 80) { // demasiado pequeño: probablemente un toque o temblor
            return false;
        }
        float ratio = Math.min(w, h) / size;
        if (ratio < 0.5f) { // muy alargado: no es un círculo
            return false;
        }
        double closure = Math.hypot(p[2 * (n - 1)] - p[0], p[2 * (n - 1) + 1] - p[1]);
        if (closure > 0.45 * size) { // el final queda lejos del principio
            return false;
        }
        // Giro acumulado entre segmentos consecutivos.
        double turn = 0;
        double prevAngle = Double.NaN;
        for (int i = 1; i < n; i++) {
            double dx = p[2 * i] - p[2 * (i - 1)];
            double dy = p[2 * i + 1] - p[2 * (i - 1) + 1];
            if (Math.hypot(dx, dy) < 1e-3) {
                continue;
            }
            double angle = Math.atan2(dy, dx);
            if (!Double.isNaN(prevAngle)) {
                double d = angle - prevAngle;
                while (d > Math.PI) d -= 2 * Math.PI;
                while (d < -Math.PI) d += 2 * Math.PI;
                turn += d;
            }
            prevAngle = angle;
        }
        return Math.abs(turn) >= MIN_TURN;
    }

    /** Biblioteca de gestos que vive solo en memoria. */
    private static final class MemoryLibrary extends GestureLibrary {
        @Override
        public boolean save() {
            return true;
        }

        @Override
        public boolean load() {
            return true;
        }
    }
}
