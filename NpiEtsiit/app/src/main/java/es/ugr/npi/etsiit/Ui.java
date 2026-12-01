package es.ugr.npi.etsiit;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.WindowInsets;

/** Utilidades de interfaz comunes: unidades y pantalla "de borde a borde" bajo la barra de estado. */
final class Ui {
    private Ui() {
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /**
     * Hace que la ventana se dibuje bajo la barra de estado (el mapa o la foto llegan hasta arriba)
     * y añade al contenedor {@code content} el relleno superior necesario para que los controles
     * no queden tapados por la hora y las notificaciones.
     *
     * @param content        contenedor de los controles (hijo directo del contenedor raíz)
     * @param darkStatusIcons true si los iconos de la barra de estado deben ser oscuros (fondo claro)
     */
    @SuppressWarnings("deprecation")
    static void edgeToEdge(Activity activity, final View content, boolean darkStatusIcons) {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (darkStatusIcons) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        activity.getWindow().getDecorView().setSystemUiVisibility(flags);

        final int left = content.getPaddingLeft();
        final int top = content.getPaddingTop();
        final int right = content.getPaddingRight();
        final int bottom = content.getPaddingBottom();
        View parent = (View) content.getParent();
        parent.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                content.setPadding(left, top + insets.getSystemWindowInsetTop(), right, bottom);
                return insets;
            }
        });
        parent.requestApplyInsets();
    }
}
