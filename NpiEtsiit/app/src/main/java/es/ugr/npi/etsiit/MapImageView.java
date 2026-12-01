package es.ugr.npi.etsiit;

import android.content.Context;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.ImageView;

/**
 * Plano de una planta usado como FONDO de pantalla. El plano se centra en la parte visible
 * (la que no tapan la barra de búsqueda ni la hoja inferior) y se desatura un poco para que
 * destaquen los controles que flotan encima.
 */
public class MapImageView extends ImageView {
    private int topInset;
    private int bottomInset;

    public MapImageView(Context context) {
        this(context, null);
    }

    public MapImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.MATRIX);
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(0.5f);
        setColorFilter(new ColorMatrixColorFilter(cm));
    }

    /** Zona que tapan los paneles flotantes (en píxeles): el plano se centra en lo que queda libre. */
    public void setInsets(int top, int bottom) {
        topInset = top;
        bottomInset = bottom;
        fit();
    }

    public void showFloor(Drawable drawable) {
        setImageDrawable(drawable);
        fit();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fit();
    }

    private void fit() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        float vw = getWidth();
        float vh = getHeight();
        float freeH = vh - topInset - bottomInset;
        if (freeH < vh * 0.25f) {
            freeH = vh * 0.25f;
        }
        float iw = d.getIntrinsicWidth();
        float ih = d.getIntrinsicHeight();
        // Un poco más grande que el hueco para que el plano "llene" la zona visible.
        float scale = Math.max(vw / iw, freeH / ih) * 1.12f;
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate((vw - iw * scale) / 2f, topInset + (freeH - ih * scale) / 2f);
        setImageMatrix(m);
    }
}
