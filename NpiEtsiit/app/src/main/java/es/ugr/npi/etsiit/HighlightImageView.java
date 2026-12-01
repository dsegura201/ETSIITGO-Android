package es.ugr.npi.etsiit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.ImageView;

/**
 * Muestra una foto y resalta encima una zona (la puerta que hay que tomar, la escalera...).
 * La zona se guarda en coordenadas normalizadas (0..1) respecto a la foto, así que con UNA
 * sola foto se pueden resaltar varias puertas distintas sin editar imágenes: basta con
 * indicar otra zona en content.json.
 *
 * El resto de la foto se oscurece y el borde de la zona "late" para llamar la atención.
 */
public class HighlightImageView extends ImageView {
    private final Paint scrimPaint = new Paint();
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    private RectF normalized;
    private boolean circle;
    private float pulse;
    private ValueAnimator animator;

    public HighlightImageView(Context context) {
        this(context, null);
    }

    public HighlightImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        scrimPaint.setColor(0x99000000);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setColor(0xFFFFFFFF);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0x22FFFFFF);
        setScaleType(ScaleType.FIT_CENTER);
    }

    /** Resalta una zona dada en coordenadas normalizadas (left, top, right, bottom entre 0 y 1). */
    public void setHighlight(RectF normalizedRect, boolean asCircle) {
        this.normalized = normalizedRect;
        this.circle = asCircle;
        invalidate();
    }

    public void clearHighlight() {
        this.normalized = null;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(900);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.addUpdateListener(a -> {
            pulse = (float) a.getAnimatedValue();
            if (normalized != null) {
                invalidate();
            }
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Drawable d = getDrawable();
        if (d == null || normalized == null) {
            return;
        }
        // Posición real de la foto dentro de la vista (FIT_CENTER aplica escala y desplazamiento).
        float[] m = new float[9];
        getImageMatrix().getValues(m);
        float sx = m[Matrix.MSCALE_X];
        float sy = m[Matrix.MSCALE_Y];
        float tx = m[Matrix.MTRANS_X];
        float ty = m[Matrix.MTRANS_Y];
        float iw = d.getIntrinsicWidth();
        float ih = d.getIntrinsicHeight();

        float imgL = tx;
        float imgT = ty;
        float imgR = tx + iw * sx;
        float imgB = ty + ih * sy;

        float l = imgL + normalized.left * iw * sx;
        float t = imgT + normalized.top * ih * sy;
        float r = imgL + normalized.right * iw * sx;
        float b = imgT + normalized.bottom * ih * sy;

        // Oscurecer todo lo que no es la zona resaltada.
        canvas.drawRect(imgL, imgT, imgR, t, scrimPaint);
        canvas.drawRect(imgL, b, imgR, imgB, scrimPaint);
        canvas.drawRect(imgL, t, l, b, scrimPaint);
        canvas.drawRect(r, t, imgR, b, scrimPaint);

        strokePaint.setStrokeWidth((4 + 4 * pulse) * density);
        RectF zone = new RectF(l, t, r, b);
        if (circle) {
            canvas.drawOval(zone, fillPaint);
            canvas.drawOval(zone, strokePaint);
        } else {
            float radius = 8 * density;
            canvas.drawRoundRect(zone, radius, radius, fillPaint);
            canvas.drawRoundRect(zone, radius, radius, strokePaint);
        }
    }
}
