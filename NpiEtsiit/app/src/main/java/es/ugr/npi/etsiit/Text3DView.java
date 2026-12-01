package es.ugr.npi.etsiit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;

/**
 * Texto en 3D: la letra tiene grosor (varias capas apiladas hacia atrás) y brillo, y la profundidad se
 * inclina según la postura del móvil (ver {@link TiltSensor}), como el fondo de pantalla de un iPhone.
 */
public class Text3DView extends View {
    private static final int LAYERS = 20;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String text = "";
    private int frontColor = 0xFF2B2BD9;
    private int sideNear = 0xFF1C1C9E;
    private int sideFar = 0xFF0B0B4F;
    private int gravity = Gravity.CENTER;
    private float stepPx;
    private float tiltX;
    private float tiltY;

    public Text3DView(Context context) {
        this(context, null);
    }

    public Text3DView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(Ui.dp(context, 56));
        stepPx = Ui.dp(context, 0.7f);
    }

    public void setText(CharSequence value) {
        text = value == null ? "" : value.toString();
        setContentDescription(text);
        requestLayout();
        invalidate();
    }

    public CharSequence getText() {
        return text;
    }

    /** Tamaño de letra en sp. */
    public void setTextSizeSp(float sp) {
        paint.setTextSize(sp * getResources().getDisplayMetrics().scaledDensity);
        requestLayout();
        invalidate();
    }

    /** Color de la cara y colores del lateral (cerca de la cara y al fondo). */
    public void setColors(int front, int sideNearColor, int sideFarColor) {
        frontColor = front;
        sideNear = sideNearColor;
        sideFar = sideFarColor;
        invalidate();
    }

    /** CENTER o START (alineado a la izquierda). */
    public void setTextGravity(int value) {
        gravity = value;
        invalidate();
    }

    /** Inclinación del móvil, de -1 a 1 en cada eje. */
    public void setTilt(float x, float y) {
        tiltX = x;
        tiltY = y;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        Paint.FontMetrics fm = paint.getFontMetrics();
        float depth = LAYERS * stepPx;
        int wantW = (int) Math.ceil(paint.measureText(text) + depth * 2 + getPaddingLeft() + getPaddingRight());
        int wantH = (int) Math.ceil(fm.descent - fm.ascent + depth * 2 + getPaddingTop() + getPaddingBottom());
        setMeasuredDimension(resolveSize(wantW, widthSpec), resolveSize(wantH, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (text.isEmpty()) {
            return;
        }
        Paint.FontMetrics fm = paint.getFontMetrics();
        float textW = paint.measureText(text);
        float depth = LAYERS * stepPx;
        float cx = (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.LEFT
                || (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.START
                ? getPaddingLeft() + depth
                : (getWidth() - textW) / 2f;
        float cy = getHeight() / 2f - (fm.ascent + fm.descent) / 2f;

        // Dirección de la profundidad: con el móvil quieto cae un poco abajo-derecha; al inclinarlo se desplaza.
        float dx = (0.30f + tiltX * 0.9f) * stepPx;
        float dy = (0.55f + tiltY * 0.9f) * stepPx;

        // Sombra suave bajo la capa del fondo.
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(sideFar);
        paint.setShadowLayer(Ui.dp(getContext(), 9), dx * LAYERS * 0.6f + Ui.dp(getContext(), 2),
                dy * LAYERS * 0.6f + Ui.dp(getContext(), 6), 0x40000000);
        canvas.drawText(text, cx - dx * LAYERS / 2f + dx * LAYERS, cy - dy * LAYERS / 2f + dy * LAYERS, paint);
        paint.clearShadowLayer();

        // Grosor: capas desde el fondo hasta la cara, de oscuro a claro.
        for (int i = LAYERS; i >= 1; i--) {
            float t = (i - 1f) / (LAYERS - 1f);
            paint.setColor(mix(sideNear, sideFar, t));
            canvas.drawText(text, cx - dx * LAYERS / 2f + dx * i, cy - dy * LAYERS / 2f + dy * i, paint);
        }

        // Cara delantera con un brillo que se desliza al inclinar.
        float fx = cx - dx * LAYERS / 2f;
        float fy = cy - dy * LAYERS / 2f;
        float top = fy + fm.ascent;
        float bottom = fy + fm.descent;
        float shift = tiltX * textW * 0.35f;
        paint.setShader(new LinearGradient(fx + shift, top, fx + textW + shift, bottom,
                new int[]{lighten(frontColor, 0.28f), frontColor, lighten(frontColor, 0.12f)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawText(text, fx, fy, paint);
        paint.setShader(null);
    }

    private static int mix(int a, int b, float t) {
        int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.rgb(r, g, bl);
    }

    private static int lighten(int color, float amount) {
        return mix(color, Color.WHITE, amount);
    }
}
