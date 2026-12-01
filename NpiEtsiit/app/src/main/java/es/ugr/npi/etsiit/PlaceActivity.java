package es.ugr.npi.etsiit;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ficha de un lugar (aula, despacho, servicio...): enseña el plano de su planta y, debajo,
 * cuántos pasos tiene la guía con fotos y si hay variante sin escaleras. Desde aquí se empieza
 * la guía paso a paso o se abre la información del aula. Si todavía no hay ruta con fotos,
 * el botón principal abre el plano de la planta.
 *
 * Con el mapa interior cargado hay además una fila "Estoy en": el usuario elige dónde está
 * (o la entrada de la ETSIIT) y la ruta se calcula desde ahí. Escanear un QR también lo fija.
 */
public class PlaceActivity extends BaseActivity {
    public static final String EXTRA_PLACE_ID = "place_id";

    private Content content;
    private Content.Place place;
    private Content.Route route;
    private MapImageView map;
    private FloorSelector selector;

    private View originRow;
    private TextView originValue;
    private Button start;
    private TextView noRoute;
    private TextView stepsValue;
    /** true si este lugar está en el mapa interior (la ruta se calcula desde el origen elegido). */
    private boolean useGraph;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_place);
        findViewById(R.id.place_back).setOnClickListener(v -> finish());
        Ui.edgeToEdge(this, findViewById(R.id.place_content), true);

        content = Content.get(this);
        String placeId = getIntent().getStringExtra(EXTRA_PLACE_ID);
        place = content == null ? null : content.place(content.officeFloorDestination(placeId));
        if (place == null) {
            showError(R.string.error_title, getString(R.string.place_unknown));
            return;
        }
        route = content.route(place.id);
        useGraph = content.hasGraph() && !content.photoOrigins(place.id).isEmpty();

        String name = Content.text(this, place.name);
        setTitle(name);
        ((TextView) findViewById(R.id.place_bar_title)).setText(name);
        ((TextView) findViewById(R.id.place_title)).setText(name);

        Content.Floor floor = content.floor(place.floor);
        String floorName = floor == null ? "" : Content.text(this, floor.name);
        ((TextView) findViewById(R.id.place_subtitle)).setText(floorName);

        stepsValue = findViewById(R.id.stat_steps_value);
        ((TextView) findViewById(R.id.stat_floor_value)).setText(BrowseActivity.floorBadge(place.floor));

        TextView info = findViewById(R.id.place_info);
        String infoText = Content.text(this, place.info);
        info.setText(infoText);
        info.setVisibility(infoText.isEmpty() ? View.GONE : View.VISIBLE);

        // Plano de su planta + selector manual (se puede mirar otra planta).
        map = findViewById(R.id.place_map);
        selector = findViewById(R.id.place_floor_selector);
        if (content.floors.isEmpty()) {
            selector.setVisibility(View.GONE);
        } else {
            selector.setFloors(content.floors, place.floor, this::showFloor);
            showFloor(place.floor);
        }
        final View sheet = findViewById(R.id.place_sheet);
        final View root = findViewById(R.id.place_map);
        final View contentView = findViewById(R.id.place_content);
        sheet.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            map.setInsets(Ui.dp(this, 70), root.getHeight() - t);
            // El selector de plantas termina justo encima de la hoja (no se mete debajo): si no cabe,
            // sus botones se encogen y así se ve siempre la planta -1.
            android.view.ViewGroup.MarginLayoutParams lp =
                    (android.view.ViewGroup.MarginLayoutParams) selector.getLayoutParams();
            int bottom = Math.max(0, contentView.getHeight() - t) + Ui.dp(this, 8);
            if (lp.bottomMargin != bottom) {
                lp.bottomMargin = bottom;
                selector.setLayoutParams(lp);
            }
        });

        // "Estoy en": solo si el lugar está en el mapa interior.
        originRow = findViewById(R.id.place_origin);
        originValue = findViewById(R.id.place_origin_value);
        // Solo se enseña si hay rutas (de los .txt de la carpeta rutas) hasta este lugar.
        originRow.setVisibility(useGraph && !content.photoOrigins(place.id).isEmpty() ? View.VISIBLE : View.GONE);
        originRow.setOnClickListener(v -> chooseOrigin());

        start = findViewById(R.id.place_start);
        noRoute = findViewById(R.id.place_no_route);
        findViewById(R.id.place_info_button).setOnClickListener(v ->
                startActivity(new Intent(this, RoomInfoActivity.class)
                        .putExtra(RoomInfoActivity.EXTRA_ROOM_ID, place.id)));
        refreshRoute();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (place != null) {
            refreshRoute(); // el origen pudo cambiar al escanear un QR
        }
    }

    /** Recalcula los datos de la ruta y el botón principal según el origen elegido. */
    private void refreshRoute() {
        if (place == null) {
            return;
        }
        boolean graphOk = false;
        if (useGraph) {
            updateOriginLabel();
            GraphRoute g = GraphRoute.build(this, content, prefs.origin(), place.id, false);
            graphOk = g.status == GraphRoute.OK || g.status == GraphRoute.NO_STEP_FREE;
            if (graphOk) {
                stepsValue.setText(String.valueOf(g.steps.size()));
                noRoute.setVisibility(View.GONE);
            } else if (route == null) {
                stepsValue.setText("–");
                noRoute.setText(R.string.route_no_path);
                noRoute.setVisibility(View.VISIBLE);
            }
        }
        if (!graphOk) {
            stepsValue.setText(route == null ? "–" : String.valueOf(route.steps.size()));
        }

        final boolean fromGraph = graphOk;
        if (fromGraph || route != null) {
            noRoute.setVisibility(View.GONE);
            start.setText(R.string.place_start);
            start.setOnClickListener(v -> {
                Intent i = new Intent(this, NavigationActivity.class);
                if (fromGraph) {
                    i.putExtra(NavigationActivity.EXTRA_DEST_PLACE, place.id);
                } else {
                    i.putExtra(NavigationActivity.EXTRA_ROUTE_ID, place.id);
                }
                startActivity(i);
            });
        } else {
            if (!useGraph) {
                noRoute.setText(R.string.route_not_available);
            }
            noRoute.setVisibility(View.VISIBLE);
            start.setText(R.string.show_floor_map);
            start.setOnClickListener(v -> startActivity(new Intent(this, FloorMapsActivity.class)
                    .putExtra(FloorMapsActivity.EXTRA_FLOOR, place.floor)));
        }
    }

    // ------------------------------------------------------------------ "Estoy en"

    private void updateOriginLabel() {
        String key = GraphRoute.photoOrigin(content, prefs.origin(), place.id);
        originValue.setText(originName(key == null ? prefs.origin() : key));
        // Con un solo origen posible no hay nada que elegir.
        boolean canChoose = content.photoOrigins(place.id).size() > 1;
        originRow.setClickable(canChoose);
        findViewById(R.id.place_origin_chevron).setVisibility(canChoose ? View.VISIBLE : View.GONE);
    }

    private String originName(String key) {
        Content.Place origin = "salida".equals(key) || key == null || key.isEmpty() ? null : content.place(key);
        return origin == null ? getString(R.string.origin_entrance) : Content.text(this, origin.name);
    }

    /** Lista de sitios desde los que se puede empezar: la entrada y todos los lugares del mapa interior. */
    private void chooseOrigin() {
        // Solo los orígenes de las rutas que existen hasta este lugar.
        final List<String> origins = content.photoOrigins(place.id);
        if (origins.size() < 2) {
            return;
        }
        final List<String> ids = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        for (String o : origins) {
            ids.add("salida".equals(o) ? "" : o);
            names.add(originName(o));
        }
        int current = Math.max(0, origins.indexOf(GraphRoute.photoOrigin(content, prefs.origin(), place.id)));
        new AlertDialog.Builder(this)
                .setTitle(R.string.origin_title)
                .setSingleChoiceItems(names.toArray(new String[0]), current, (d, which) -> {
                    prefs.setOrigin(ids.get(which));
                    Content.Place chosen = content.place(ids.get(which));
                    if (chosen != null) {
                        prefs.setFloor(chosen.floor);
                    }
                    d.dismiss();
                    refreshRoute();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showFloor(int floorId) {
        Content.Floor floor = content.floor(floorId);
        if (floor == null) {
            return;
        }
        int res = getResources().getIdentifier(floor.drawable, "drawable", getPackageName());
        map.showFloor(getDrawable(res != 0 ? res : R.drawable.photo_missing));
        map.setContentDescription(Content.text(this, floor.name));
        selector.select(floorId);
    }
}
