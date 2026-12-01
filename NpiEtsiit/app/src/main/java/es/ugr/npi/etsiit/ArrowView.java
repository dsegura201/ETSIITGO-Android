package es.ugr.npi.etsiit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/**
 * Flecha de brújula: apunta hacia arriba cuando el usuario mira en la dirección correcta.
 * La pantalla de guía gira la flecha según (rumbo hacia el destino - orientación del móvil).
 */
public class ArrowView extends View {
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float angle;

    public ArrowView(Context context) {
        this(context, null);
    }

    public ArrowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        float density = context.getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2 * density);
        ring.setColor(0x33FFFFFF);
        arrow.setStyle(Paint.Style.FILL);
        arrow.setColor(0xFFFFFFFF);
    }

    /** Ángulo en grados, en sentido horario; 0 = la flecha apunta hacia arriba. */
    public void setAngle(float degrees) {
        this.angle = degrees;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(cx, cy) * 0.92f;

        canvas.drawCircle(cx, cy, r, ring);

        canvas.save();
        canvas.rotate(angle, cx, cy);
        path.reset();
        path.moveTo(cx, cy - r * 0.8f);                 // punta
        path.lineTo(cx + r * 0.42f, cy + r * 0.15f);
        path.lineTo(cx + r * 0.14f, cy + r * 0.15f);
        path.lineTo(cx + r * 0.14f, cy + r * 0.7f);
        path.lineTo(cx - r * 0.14f, cy + r * 0.7f);
        path.lineTo(cx - r * 0.14f, cy + r * 0.15f);
        path.lineTo(cx - r * 0.42f, cy + r * 0.15f);
        path.close();
        canvas.drawPath(path, arrow);
        canvas.restore();
    }
}
