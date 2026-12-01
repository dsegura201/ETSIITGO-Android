// Pruebas de la lógica de ruido. Ejecutar (desde la raíz del proyecto):
//   mkdir -p /tmp/nt/es/ugr/npi/etsiit && cp tools/NoiseTest.java /tmp/nt/es/ugr/npi/etsiit/ \
//   && javac -d /tmp/nt app/src/main/java/es/ugr/npi/etsiit/NoiseLevel.java /tmp/nt/es/ugr/npi/etsiit/NoiseTest.java \
//   && java -cp /tmp/nt es.ugr.npi.etsiit.NoiseTest
package es.ugr.npi.etsiit;

public class NoiseTest {
    static int checks, failures;
    static void check(boolean ok, String msg) { checks++; if (!ok) { failures++; System.out.println("FAIL: " + msg); } }
    static boolean near(double a, double b, double eps) { return Math.abs(a - b) <= eps; }

    public static void main(String[] a) {
        // RMS / dBFS
        short[] silence = new short[1000];
        check(NoiseLevel.rmsDbfs(silence, silence.length) == Double.NEGATIVE_INFINITY, "silencio total -> -inf");
        check(NoiseLevel.toDb(Double.NEGATIVE_INFINITY) == NoiseLevel.MIN_DB, "-inf dB -> mínimo");
        short[] full = new short[1000];
        for (int i = 0; i < full.length; i++) full[i] = (i % 2 == 0) ? Short.MAX_VALUE : Short.MIN_VALUE;
        check(near(NoiseLevel.rmsDbfs(full, full.length), 0.0, 0.01), "onda cuadrada a fondo de escala ≈ 0 dBFS");
        short[] half = new short[1000];
        for (int i = 0; i < half.length; i++) half[i] = (i % 2 == 0) ? (short) 16384 : (short) -16384;
        check(near(NoiseLevel.rmsDbfs(half, half.length), -6.02, 0.02), "mitad de amplitud ≈ -6 dBFS");
        check(near(NoiseLevel.rmsDbfs(half, 500), -6.02, 0.02), "usa solo 'length' muestras");
        check(NoiseLevel.rmsDbfs(null, 10) == Double.NEGATIVE_INFINITY, "buffer nulo");
        check(NoiseLevel.rmsDbfs(half, 0) == Double.NEGATIVE_INFINITY, "longitud 0");
        check(NoiseLevel.rmsDbfs(half, 5000) > -7, "longitud mayor que el buffer no falla");

        // dBFS -> dB
        check(near(NoiseLevel.toDb(-40), 50, 1e-4), "-40 dBFS -> 50 dB");
        check(NoiseLevel.toDb(0) == 90f, "0 dBFS -> 90 dB");
        check(NoiseLevel.toDb(30) == NoiseLevel.MAX_DB, "recorta al máximo");
        check(NoiseLevel.toDb(-200) == NoiseLevel.MIN_DB, "recorta al mínimo");
        check(NoiseLevel.toDb(Double.NaN) == NoiseLevel.MIN_DB, "NaN -> mínimo");

        // Clasificación (límites exactos)
        check(NoiseLevel.classify(20) == NoiseLevel.QUIET, "20 -> silencio");
        check(NoiseLevel.classify(29.99f) == NoiseLevel.QUIET, "29.99 -> silencio");
        check(NoiseLevel.classify(30) == NoiseLevel.MODERATE, "30 -> moderado");
        check(NoiseLevel.classify(39.99f) == NoiseLevel.MODERATE, "39.99 -> moderado");
        check(NoiseLevel.classify(40) == NoiseLevel.LOUD, "40 -> ruidoso");
        check(NoiseLevel.classify(100) == NoiseLevel.LOUD, "100 -> ruidoso");
        boolean mono = true; int prev = 0;
        for (float d = 20; d <= 100; d += 0.5f) { int c = NoiseLevel.classify(d); if (c < prev) mono = false; prev = c; }
        check(mono, "la clasificación es monótona");

        // Suavizado
        check(NoiseLevel.smooth(Float.NaN, 60) == 60, "primer valor sin suavizar");
        float s = 30; for (int i = 0; i < 60; i++) s = NoiseLevel.smooth(s, 70);
        check(near(s, 70, 0.01), "el suavizado converge al valor estable");
        check(NoiseLevel.smooth(30, 70) > 30 && NoiseLevel.smooth(30, 70) < 70, "un paso queda entre ambos");

        // Avisos: sostenido 5 s, espera 30 s
        NoiseLevel.AlertTracker t = new NoiseLevel.AlertTracker(5000, 30000);
        check(!t.update(70, 0), "ruido alto recién empezado: no avisa");
        check(!t.update(70, 4999), "4,999 s: aún no");
        check(t.update(70, 5000), "5 s seguidos: avisa");
        check(!t.update(70, 6000), "no repite dentro del tiempo de espera");
        check(!t.update(70, 34999), "justo antes de acabar la espera: no");
        check(t.update(70, 35000), "tras la espera y con ruido sostenido: avisa otra vez");
        NoiseLevel.AlertTracker u = new NoiseLevel.AlertTracker(5000, 30000);
        u.update(70, 0); u.update(70, 3000); u.update(25, 4000); // se calla: reinicia
        check(!u.update(70, 5000), "tras un silencio el contador vuelve a cero");
        check(!u.update(70, 9999), "solo 4,999 s desde que volvió el ruido");
        check(u.update(70, 10000), "5 s desde que volvió el ruido");
        NoiseLevel.AlertTracker m = new NoiseLevel.AlertTracker(5000, 30000);
        boolean fired = false;
        for (long ms = 0; ms < 60000; ms += 250) fired |= m.update(35, ms); // moderado
        check(!fired, "el ruido moderado nunca avisa");
        NoiseLevel.AlertTracker g = new NoiseLevel.AlertTracker(5000, 30000);
        boolean golpe = false;
        for (long ms = 0; ms < 60000; ms += 250) golpe |= g.update(ms >= 10000 && ms < 11000 ? 80 : 35, ms);
        check(!golpe, "un golpe de 1 s no avisa");
        t.reset();
        check(!t.update(70, 100000), "reset borra el estado");

        // Simulación 1 minuto de conversación (≈ 60 dB) con 250 ms por muestra: avisa y respeta la espera
        NoiseLevel.AlertTracker sim = new NoiseLevel.AlertTracker(5000, 30000);
        int avisos = 0; float lvl = Float.NaN;
        for (long ms = 0; ms <= 65000; ms += 250) { lvl = NoiseLevel.smooth(lvl, 62f); if (sim.update(lvl, ms)) avisos++; }
        check(avisos == 3, "en 65 s de conversación: 3 avisos (5 s, 35 s, 65 s), hay " + avisos);

        System.out.println(checks + " comprobaciones, " + failures + " fallos");
        System.exit(failures == 0 ? 0 : 1);
    }
}
