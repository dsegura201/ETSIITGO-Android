package es.ugr.npi.etsiit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Barra del nivel de ruido: tres zonas (silencio, moderado, ruidoso) y una marca blanca
 * que indica el nivel actual. Es solo visual; el texto de la pantalla da la misma información.
 */
public class NoiseBarView extends View {
    /** Rango de decibelios que se dibuja (por debajo/encima se recorta). */
    private static final float SHOWN_MIN_DB = 20f;
    private static final float SHOWN_MAX_DB = 70f;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF();
    private final Path clip = new Path();
    private float db = SHOWN_MIN_DB;

    public NoiseBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        markerFill.setColor(0xFFFFFFFF);
        markerStroke.setStyle(Paint.Style.STROKE);
        markerStroke.setColor(0xFF1F2933);
        markerStroke.setStrokeWidth(3f * getResources().getDisplayMetrics().density);
    }

    public void setLevel(float db) {
        this.db = db;
        invalidate();
    }

    private float x(float value) {
        float t = (Math.max(SHOWN_MIN_DB, Math.min(SHOWN_MAX_DB, value)) - SHOWN_MIN_DB)
                / (SHOWN_MAX_DB - SHOWN_MIN_DB);
        return track.left + t * track.width();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float density = getResources().getDisplayMetrics().density;
        float markerRadius = 11f * density;
        float barHeight = 14f * density;
        float cy = getHeight() / 2f;
        track.set(markerRadius, cy - barHeight / 2f, getWidth() - markerRadius, cy + barHeight / 2f);

        clip.reset();
        clip.addRoundRect(track, barHeight / 2f, barHeight / 2f, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        zone(canvas, SHOWN_MIN_DB, NoiseLevel.QUIET_MAX_DB, R.color.noise_quiet);
        zone(canvas, NoiseLevel.QUIET_MAX_DB, NoiseLevel.MODERATE_MAX_DB, R.color.noise_moderate);
        zone(canvas, NoiseLevel.MODERATE_MAX_DB, SHOWN_MAX_DB, R.color.noise_loud);
        canvas.restore();

        float mx = x(db);
        canvas.drawCircle(mx, cy, markerRadius, markerFill);
        canvas.drawCircle(mx, cy, markerRadius, markerStroke);
    }

    private void zone(Canvas canvas, float from, float to, int colorRes) {
        fill.setColor(getResources().getColor(colorRes, null));
        canvas.drawRect(x(from), track.top, x(to), track.bottom, fill);
    }
}
