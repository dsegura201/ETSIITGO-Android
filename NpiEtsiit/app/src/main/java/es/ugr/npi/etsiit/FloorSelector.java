package es.ugr.npi.etsiit;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Selector MANUAL de planta: una columna de botones (5, 4, 3 ... 0, -1) sobre el mapa.
 * El usuario toca la planta en la que está (o la que quiere ver) y el mapa cambia a ella.
 * Se usa en la pantalla principal, en la ficha de un lugar y en los planos de planta.
 */
public class FloorSelector extends LinearLayout {
    public interface Listener {
        void onFloorSelected(int floorId);
    }

    private final List<TextView> items = new ArrayList<>();
    private final List<Integer> ids = new ArrayList<>();
    private Listener listener;

    public FloorSelector(Context context) {
        this(context, null);
    }

    public FloorSelector(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        setBackgroundResource(R.drawable.bg_glass);
        int pad = Ui.dp(context, 5);
        setPadding(pad, pad, pad, pad);
        setElevation(Ui.dp(context, 4));
    }

    /**
     * Si el espacio disponible en vertical no basta para todas las plantas (pantalla baja, apaisada,
     * letra grande), los botones se encogen para que quepan TODAS, incluida la -1 de abajo.
     */
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int mode = MeasureSpec.getMode(heightMeasureSpec);
        int n = items.size();
        if (n > 0) {
            int normal = Ui.dp(getContext(), 40);
            int per = normal;
            if (mode != MeasureSpec.UNSPECIFIED) {
                int free = MeasureSpec.getSize(heightMeasureSpec) - getPaddingTop() - getPaddingBottom();
                per = Math.max(Ui.dp(getContext(), 22), Math.min(normal, free / n - Ui.dp(getContext(), 2)));
            }
            for (TextView t : items) {
                t.getLayoutParams().height = per;
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    /** Rellena el selector con las plantas del edificio (de la más alta a la más baja). */
    public void setFloors(List<Content.Floor> floors, int selectedId, Listener listener) {
        this.listener = listener;
        removeAllViews();
        items.clear();
        ids.clear();
        for (int i = floors.size() - 1; i >= 0; i--) {
            final Content.Floor floor = floors.get(i);
            TextView t = new TextView(getContext());
            LayoutParams lp = new LayoutParams(Ui.dp(getContext(), 44), Ui.dp(getContext(), 40));
            lp.topMargin = Ui.dp(getContext(), 1);
            lp.bottomMargin = Ui.dp(getContext(), 1);
            t.setLayoutParams(lp);
            t.setGravity(Gravity.CENTER);
            t.setText(String.valueOf(floor.id));
            t.setTextSize(15);
            t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
            t.setTextColor(getResources().getColorStateList(R.color.floor_text, getContext().getTheme()));
            t.setBackgroundResource(R.drawable.bg_floor_item);
            t.setClickable(true);
            t.setFocusable(true);
            t.setContentDescription(getContext().getString(R.string.floor_option,
                    Content.text(getContext(), floor.name)));
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    select(floor.id);
                    if (FloorSelector.this.listener != null) {
                        FloorSelector.this.listener.onFloorSelected(floor.id);
                    }
                }
            });
            addView(t);
            items.add(t);
            ids.add(floor.id);
        }
        select(selectedId);
    }

    /** Marca una planta como la elegida (sin avisar al listener). */
    public void select(int floorId) {
        for (int i = 0; i < items.size(); i++) {
            items.get(i).setSelected(ids.get(i) == floorId);
        }
    }
}
