package es.ugr.npi.etsiit;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/**
 * Imagen con zoom multitáctil: pellizco con dos dedos para ampliar, arrastre con un dedo
 * para moverse y doble toque para alternar entre "ajustada" y ampliada.
 * Se usa para los planos de planta del edificio.
 */
public class ZoomImageView extends ImageView {
    private static final float MAX_ZOOM_FACTOR = 6f;

    private final Matrix matrix = new Matrix();
    private final float[] values = new float[9];
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private float fitScale = 1f;

    public ZoomImageView(Context context) {
        this(context, null);
    }

    public ZoomImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.MATRIX);

        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        float current = currentScale();
                        float target = Math.max(fitScale,
                                Math.min(current * detector.getScaleFactor(), fitScale * MAX_ZOOM_FACTOR));
                        float factor = target / current;
                        matrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                        applyMatrix();
                        return true;
                    }
                });

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (scaleDetector.isInProgress()) {
                    return false;
                }
                matrix.postTranslate(-dx, -dy);
                applyMatrix();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (currentScale() > fitScale * 1.05f) {
                    fitToView();
                } else {
                    float factor = 2.5f;
                    matrix.postScale(factor, factor, e.getX(), e.getY());
                    applyMatrix();
                }
                return true;
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fitToView();
    }

    @Override
    public void setImageDrawable(Drawable drawable) {
        super.setImageDrawable(drawable);
        fitToView();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Evita que un ScrollView padre robe el arrastre.
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_UP) {
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Ajusta la imagen entera dentro de la vista y la centra. */
    private void fitToView() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        float dw = d.getIntrinsicWidth();
        float dh = d.getIntrinsicHeight();
        fitScale = Math.min(getWidth() / dw, getHeight() / dh);
        matrix.reset();
        matrix.postScale(fitScale, fitScale);
        matrix.postTranslate((getWidth() - dw * fitScale) / 2f, (getHeight() - dh * fitScale) / 2f);
        setImageMatrix(matrix);
    }

    private float currentScale() {
        matrix.getValues(values);
        return values[Matrix.MSCALE_X];
    }

    /** Aplica la matriz evitando que la imagen se salga de la vista. */
    private void applyMatrix() {
        Drawable d = getDrawable();
        if (d != null) {
            matrix.getValues(values);
            float sw = d.getIntrinsicWidth() * values[Matrix.MSCALE_X];
            float sh = d.getIntrinsicHeight() * values[Matrix.MSCALE_Y];
            float tx = values[Matrix.MTRANS_X];
            float ty = values[Matrix.MTRANS_Y];
            float dx = 0;
            float dy = 0;
            if (sw <= getWidth()) {
                dx = (getWidth() - sw) / 2f - tx;
            } else if (tx > 0) {
                dx = -tx;
            } else if (tx + sw < getWidth()) {
                dx = getWidth() - (tx + sw);
            }
            if (sh <= getHeight()) {
                dy = (getHeight() - sh) / 2f - ty;
            } else if (ty > 0) {
                dy = -ty;
            } else if (ty + sh < getHeight()) {
                dy = getHeight() - (ty + sh);
            }
            matrix.postTranslate(dx, dy);
        }
        setImageMatrix(matrix);
    }
}
