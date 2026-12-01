package es.ugr.npi.etsiit;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.ImageView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pantalla de listas con buscador. Según el modo muestra:
 *  - PLACES:   lugares a los que ir (aulas, servicios...) -> guía con fotos
 *  - TEACHERS: profesores (despacho, tutorías, si están en tutoría ahora)
 *  - SERVICES: servicios de la UGR (secretaría, biblioteca, comedor, becas, Erasmus...)
 *  - EVENTS:   conferencias, cursos, seminarios...
 *  - OUTSIDE:  formas de llegar a la facultad desde fuera (autobús, metro...)
 *  - LEAVE:    rutas con fotos para ir desde la facultad a otros sitios (metro, autobús...)
 */
public class BrowseActivity extends BaseActivity {
    public static final String EXTRA_MODE = "mode";
    public static final int MODE_PLACES = 0;
    public static final int MODE_TEACHERS = 1;
    public static final int MODE_SERVICES = 2;
    public static final int MODE_EVENTS = 3;
    public static final int MODE_OUTSIDE = 4;
    public static final int MODE_LEAVE = 5;
    /** Elemento de la lista de "Cómo llegar" que abre el apartado "Cómo ir desde la ETSIIT". */
    private static final String KEY_LEAVE = "__leave";
    /** Las rutas "desde la ETSIIT" son las de content.json cuyo id empieza así. */
    private static final String LEAVE_PREFIX = "walk_leave_";

    /** Elemento genérico de la lista. */
    private static final class Item {
        String key;
        String title;
        String subtitle;
        String searchText;
        /** Tipo de lugar (room, office...) para los filtros; vacío en el resto de modos. */
        String type = "";
        int iconRes;
        /** Etiqueta pequeña a la derecha (planta del lugar); vacía si no hay. */
        String badge = "";
    }

    private Content content;
    private int mode;
    private final List<Item> all = new ArrayList<>();
    private final List<Item> shown = new ArrayList<>();
    private ArrayAdapter<Item> adapter;
    private EditText search;
    private String typeFilter = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browse);
        findViewById(R.id.browse_back).setOnClickListener(v -> finish());

        content = Content.get(this);
        if (content == null) {
            showError(R.string.error_title, getString(R.string.error_content));
            return;
        }
        mode = getIntent().getIntExtra(EXTRA_MODE, MODE_PLACES);

        TextView header = findViewById(R.id.browse_header);
        TextView title = findViewById(R.id.browse_title);
        View searchBox = findViewById(R.id.browse_search_box);
        final View clear = findViewById(R.id.browse_clear);
        search = findViewById(R.id.browse_search);
        ListView list = findViewById(R.id.browse_list);
        list.setEmptyView(findViewById(R.id.browse_empty));

        int titleRes;
        switch (mode) {
            case MODE_TEACHERS:
                titleRes = R.string.teachers;
                search.setHint(R.string.search_teachers);
                break;
            case MODE_SERVICES:
                titleRes = R.string.services;
                search.setHint(R.string.search_services);
                break;
            case MODE_EVENTS:
                titleRes = R.string.events;
                searchBox.setVisibility(View.GONE);
                break;
            case MODE_OUTSIDE:
                titleRes = R.string.outside_routes;
                searchBox.setVisibility(View.GONE);
                header.setText(R.string.outside_header);
                header.setVisibility(View.VISIBLE);
                break;
            case MODE_LEAVE:
                titleRes = R.string.leave_routes;
                searchBox.setVisibility(View.GONE);
                header.setText(R.string.leave_header);
                header.setVisibility(View.VISIBLE);
                break;
            default:
                titleRes = R.string.navigate;
                search.setHint(R.string.search_places);
                break;
        }
        setTitle(titleRes);
        title.setText(titleRes);

        buildItems();
        if (mode == MODE_PLACES) {
            buildChips();
        }

        adapter = new ArrayAdapter<Item>(this, R.layout.item_result, R.id.item_title, shown) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View row = convertView != null ? convertView
                        : LayoutInflater.from(getContext()).inflate(R.layout.item_result, parent, false);
                Item item = getItem(position);
                ((TextView) row.findViewById(R.id.item_title)).setText(item.title);
                ((ImageView) row.findViewById(R.id.item_icon)).setImageResource(item.iconRes);
                TextView sub = row.findViewById(R.id.item_subtitle);
                sub.setText(item.subtitle);
                sub.setVisibility(item.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
                TextView badge = row.findViewById(R.id.item_badge);
                badge.setText(item.badge);
                badge.setVisibility(item.badge.isEmpty() ? View.GONE : View.VISIBLE);
                return row;
            }
        };
        list.setAdapter(adapter);
        applyFilter("");

        clear.setOnClickListener(v -> search.setText(""));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                applyFilter(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        list.setOnItemClickListener((parent, view, position, id) -> onItemChosen(shown.get(position)));
    }

    // ------------------------------------------------------------------ Construcción de la lista

    private void buildItems() {
        all.clear();
        switch (mode) {
            case MODE_TEACHERS:
                for (Content.Teacher t : content.teachers) {
                    add(t.id, t.name, officeText(t), t.name).iconRes = R.drawable.ic_person;
                }
                break;
            case MODE_SERVICES:
                for (Content.Service s : content.services) {
                    String name = Content.text(this, s.name);
                    add(s.id, name, placeName(content, s.place), name).iconRes = R.drawable.ic_building;
                }
                break;
            case MODE_EVENTS:
                for (Content.EventItem e : content.upcomingEvents()) {
                    add(e.id, Content.text(this, e.title), e.date, Content.text(this, e.title))
                            .iconRes = R.drawable.ic_event;
                }
                break;
            case MODE_OUTSIDE:
                for (Content.Outside o : content.outside) {
                    Item item = add(o.id, Content.text(this, o.title), Content.text(this, o.description), "");
                    item.iconRes = "metro".equals(o.id) ? R.drawable.ic_metro
                            : "car".equals(o.id) ? R.drawable.ic_car : R.drawable.ic_bus;
                }
                // Al final, el apartado para ir desde la facultad a otros sitios.
                add(KEY_LEAVE, getString(R.string.leave_routes), getString(R.string.leave_entry_sub), "")
                        .iconRes = R.drawable.ic_route;
                break;
            case MODE_LEAVE:
                for (Content.Route r : content.routes) {
                    if (r.id == null || !r.id.startsWith(LEAVE_PREFIX) || r.steps.isEmpty()) {
                        continue;
                    }
                    Item item = add(r.id, Content.text(this, r.title),
                            getString(R.string.leave_item_sub, r.steps.size()), "");
                    item.iconRes = r.id.contains("metro") ? R.drawable.ic_metro : R.drawable.ic_bus;
                }
                break;
            default:
                for (Content.Place p : content.places) {
                    if (p.hidden) {
                        continue;
                    }
                    Content.Floor f = content.floor(p.floor);
                    String floorName = f == null ? "" : Content.text(this, f.name);
                    String type = typeLabel(p.type);
                    String subtitle = floorName.isEmpty() ? type : type + " · " + floorName;
                    String name = Content.text(this, p.name);
                    Item item = add(p.id, name, subtitle, name + " " + p.keywords + " " + type);
                    item.type = p.type;
                    item.iconRes = placeIcon(p.type);
                    item.badge = floorBadge(p.floor);
                }
                break;
        }
        if (mode != MODE_OUTSIDE && mode != MODE_LEAVE) {
            Collections.sort(all, new Comparator<Item>() {
                @Override
                public int compare(Item a, Item b) {
                    return a.title.compareToIgnoreCase(b.title);
                }
            });
        }
    }

    private Item add(String key, String title, String subtitle, String search) {
        Item i = new Item();
        i.key = key;
        i.title = title;
        i.subtitle = subtitle == null ? "" : subtitle;
        i.searchText = normalize(search);
        i.iconRes = R.drawable.ic_place;
        all.add(i);
        return i;
    }

    /** Icono según el tipo de lugar. */
    private static int placeIcon(String type) {
        switch (type) {
            case "room":
                return R.drawable.ic_school;
            case "office":
                return R.drawable.ic_person;
            case "service":
                return R.drawable.ic_building;
            default:
                return R.drawable.ic_place;
        }
    }

    /** "P2" para la planta 2, "S1" para el sótano. */
    static String floorBadge(int floor) {
        return floor < 0 ? "S" + (-floor) : "P" + floor;
    }

    /** Filtros "Todo / Aulas / Despachos..." con los tipos de lugar que existen. */
    private void buildChips() {
        Set<String> types = new LinkedHashSet<>();
        for (Item i : all) {
            if (!i.type.isEmpty()) {
                types.add(i.type);
            }
        }
        if (types.size() < 2) {
            return;
        }
        LinearLayout row = findViewById(R.id.browse_chips);
        HorizontalScrollView scroll = findViewById(R.id.browse_chips_scroll);
        scroll.setVisibility(View.VISIBLE);
        row.removeAllViews();
        addChip(row, getString(R.string.search_all), "");
        for (String type : types) {
            addChip(row, typeLabel(type), type);
        }
        selectChip(row, "");
    }

    private void addChip(final LinearLayout row, String label, final String type) {
        TextView chip = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40));
        lp.rightMargin = Ui.dp(this, 8);
        chip.setLayoutParams(lp);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        chip.setText(label);
        chip.setTextSize(14);
        chip.setTypeface(chip.getTypeface(), android.graphics.Typeface.BOLD);
        chip.setTextColor(getResources().getColorStateList(R.color.chip_filter_text, getTheme()));
        chip.setBackgroundResource(R.drawable.bg_chip_filter);
        chip.setTag(type);
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(v -> {
            typeFilter = type;
            selectChip(row, type);
            applyFilter(search.getText().toString());
        });
        row.addView(chip);
    }

    private static void selectChip(LinearLayout row, String type) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View chip = row.getChildAt(i);
            chip.setSelected(type.equals(chip.getTag()));
        }
    }

    /** Traduce el tipo de lugar (room, office...) usando strings.xml (type_room, type_office...). */
    private String typeLabel(String type) {
        int id = getResources().getIdentifier("type_" + type, "string", getPackageName());
        return id == 0 ? type : getString(id);
    }

    private void applyFilter(String query) {
        String q = normalize(query);
        shown.clear();
        for (Item i : all) {
            boolean typeOk = typeFilter.isEmpty() || typeFilter.equals(i.type);
            if (typeOk && (q.isEmpty() || i.searchText.contains(q))) {
                shown.add(i);
            }
        }
        adapter.notifyDataSetChanged();
    }

    /** Minúsculas y sin acentos, para que "biblioteca" encuentre "Biblioteca" y "tutorias" a "tutorías". */
    private static String normalize(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").toLowerCase();
    }

    // ------------------------------------------------------------------ Acciones al elegir

    private void onItemChosen(Item item) {
        switch (mode) {
            case MODE_TEACHERS:
                showTeacher(content.teacher(item.key));
                break;
            case MODE_SERVICES:
                for (Content.Service s : content.services) {
                    if (s.id.equals(item.key)) {
                        showService(s);
                    }
                }
                break;
            case MODE_EVENTS:
                for (Content.EventItem e : content.upcomingEvents()) {
                    if (e.id.equals(item.key)) {
                        showEvent(e);
                    }
                }
                break;
            case MODE_OUTSIDE:
                if (KEY_LEAVE.equals(item.key)) {
                    startActivity(new Intent(this, BrowseActivity.class).putExtra(EXTRA_MODE, MODE_LEAVE));
                } else {
                    showOutside(content.outside(item.key));
                }
                break;
            case MODE_LEAVE: {
                // Guía con fotos paso a paso desde la ETSIIT hasta el destino elegido.
                Intent i = new Intent(this, NavigationActivity.class);
                i.putExtra(NavigationActivity.EXTRA_ROUTE_ID, item.key);
                startActivity(i);
                break;
            }
            default:
                openPlace(item.key);
                break;
        }
    }

    private void showTeacher(final Content.Teacher t) {
        if (t == null) {
            return;
        }
        TimeProvider.Now now = TimeProvider.now(this);
        StringBuilder sb = new StringBuilder();
        if (!officeText(t).isEmpty()) {
            sb.append(getString(R.string.teacher_office, officeText(t))).append('\n');
        }
        if (!t.tutoring.isEmpty()) {
            sb.append('\n').append(getString(R.string.teacher_tutoring)).append('\n');
            for (Content.TimeSlot s : t.tutoring) {
                sb.append("  ").append(TimeProvider.dayName(this, s.day)).append(' ')
                        .append(TimeProvider.format(s.start)).append('–')
                        .append(TimeProvider.format(s.end)).append('\n');
            }
        }
        if (content.isTutoringNow(t, now)) {
            sb.append('\n').append(getString(R.string.teacher_in_tutoring_now));
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(t.name)
                .setMessage(sb.toString())
                .setNegativeButton(R.string.close, null);
        String destination = content.officeFloorDestination(t.office.isEmpty() ? t.officeLabel : t.office);
        if (!content.photoOrigins(destination).isEmpty()) {
            b.setPositiveButton(R.string.take_me_to_office, (d, w) -> openPlace(destination));
        }
        if (!t.email.isEmpty()) {
            b.setNeutralButton(R.string.send_email, (d, w) -> sendEmail(t.email));
        }
        b.show();
    }

    /** Muestra el despacho individual; office conserva el destino de la ruta a su planta. */
    private String officeText(Content.Teacher t) {
        return t.officeLabel.isEmpty() ? placeName(content, t.office) : t.officeLabel;
    }

    private void sendEmail(String address) {
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + address)));
        } catch (ActivityNotFoundException e) {
            showError(R.string.error_title, getString(R.string.error_no_email_app));
        }
    }

    private void showService(final Content.Service s) {
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(Content.text(this, s.name))
                .setMessage(Content.text(this, s.info))
                .setNegativeButton(R.string.close, null);
        if (content.place(s.place) != null) {
            b.setPositiveButton(R.string.take_me_there, (d, w) -> openPlace(s.place));
        }
        if (!s.url.isEmpty()) {
            b.setNeutralButton(R.string.open_website, (d, w) -> NetUtil.openUrl(this, s.url));
        }
        b.show();
    }

    private void showEvent(final Content.EventItem e) {
        String message = e.date + "\n\n" + Content.text(this, e.description);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(Content.text(this, e.title))
                .setMessage(message)
                .setNegativeButton(R.string.close, null);
        if (content.place(e.place) != null) {
            b.setPositiveButton(R.string.take_me_there, (d, w) -> openPlace(e.place));
        }
        b.show();
    }

    private void showOutside(final Content.Outside o) {
        if (o == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(Content.text(this, o.title))
                .setMessage(Content.text(this, o.description))
                .setPositiveButton(R.string.outside_took_it, (d, w) -> {
                    Intent i = new Intent(this, CompassActivity.class);
                    i.putExtra(CompassActivity.EXTRA_OUTSIDE_ID, o.id);
                    startActivity(i);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
