package es.ugr.npi.etsiit;

import android.os.Bundle;
import android.view.View;

/**
 * Planos de las plantas del edificio (renders del modelo 3D) con zoom multitáctil:
 * pellizco para ampliar, arrastre para moverse y doble toque para ajustar.
 */
public class FloorMapsActivity extends BaseActivity {
    public static final String EXTRA_FLOOR = "floor";

    private Content content;
    private ZoomImageView image;
    private FloorSelector selector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_floor_maps);
        findViewById(R.id.floor_back).setOnClickListener(v -> finish());
        final View contentView = findViewById(R.id.floor_content);
        Ui.edgeToEdge(this, contentView, true);
        // Además de la barra de estado, respetamos la barra de navegación de abajo: sin esto el aviso
        // y la planta -1 quedaban por debajo de los botones del sistema.
        ((View) contentView.getParent()).setOnApplyWindowInsetsListener((v, insets) -> {
            contentView.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        ((View) contentView.getParent()).requestApplyInsets();
        setTitle(R.string.floor_maps);

        content = Content.get(this);
        if (content == null || content.floors.isEmpty()) {
            showError(R.string.error_title, getString(R.string.error_content));
            return;
        }
        image = findViewById(R.id.floor_image);
        selector = findViewById(R.id.floor_selector);

        Content.Floor start = content.floor(getIntent().getIntExtra(EXTRA_FLOOR, 0));
        if (start == null) {
            start = content.floors.get(0);
        }
        selector.setFloors(content.floors, start.id, floorId -> showFloor(content.floor(floorId)));
        showFloor(start);
    }

    private void showFloor(Content.Floor floor) {
        if (floor == null) {
            return;
        }
        int resId = getResources().getIdentifier(floor.drawable, "drawable", getPackageName());
        // setImageDrawable (y no setImageResource) para que la vista reajuste el zoom al cambiar de planta.
        image.setImageDrawable(getDrawable(resId != 0 ? resId : R.drawable.photo_missing));
        image.setContentDescription(Content.text(this, floor.name));
        selector.select(floor.id);
    }
}
