package es.ugr.npi.etsiit;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Perfil del usuario (identificación y personalización):
 *  - nombre,
 *  - idioma (sistema / español / inglés),
 *  - accesibilidad: movilidad reducida, baja visión, controles por gestos, vibración,
 *  - asignaturas que cursa y, de cada una, su grupo de teoría (A mañana / B tarde, si hay turnos)
 *    y su subgrupo de prácticas dentro de él; con eso se calcula "mi próxima clase" y "mi horario",
 *  - modo demo: fijar un día y una hora simulados para enseñar el QR dependiente del tiempo.
 */
public class ProfileActivity extends BaseActivity {
    public static final String EXTRA_FIRST_RUN = "first_run";

    private static final String[] LANG_VALUES = {Prefs.LANG_SYSTEM, "es", "en"};

    private Content content;
    private EditText nameField;
    private Spinner languageSpinner;
    private CheckBox mobility;
    private CheckBox vision;
    private CheckBox gestures;
    private CheckBox vibration;
    private TextView subjectsText;
    private View subgroupsBox;
    private LinearLayout subgroupsList;
    private Switch demoSwitch;
    private View demoBox;
    private Spinner demoDay;
    private Button demoTimeButton;
    private LinearLayout favsList;
    /** Un desplegable por categoría (mismo orden que {@link Friends#KEYS}). */
    private final Spinner[] favSpinners = new Spinner[Friends.KEYS.length];

    private final Set<String> selectedSubjects = new HashSet<>();
    /** Grupo de teoría elegido (A/B): id de asignatura -> grupo (sin entrada = sin elegir). */
    private final Map<String, String> selectedTheory = new HashMap<>();
    /** Subgrupo de prácticas elegido, dentro del grupo de teoría: id de asignatura -> subgrupo. */
    private final Map<String, String> selectedSubgroups = new HashMap<>();
    private int demoMinutes;
    private boolean firstRun;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        content = Content.get(this);
        firstRun = getIntent().getBooleanExtra(EXTRA_FIRST_RUN, false);
        if (!firstRun) {
            enableUp();
        }
        setTitle(R.string.profile);

        nameField = findViewById(R.id.profile_name);
        languageSpinner = findViewById(R.id.profile_language);
        mobility = findViewById(R.id.profile_mobility);
        vision = findViewById(R.id.profile_vision);
        gestures = findViewById(R.id.profile_gestures);
        vibration = findViewById(R.id.profile_vibration);
        subjectsText = findViewById(R.id.profile_subjects_text);
        subgroupsBox = findViewById(R.id.profile_subgroups_box);
        subgroupsList = findViewById(R.id.profile_subgroups_list);
        demoSwitch = findViewById(R.id.profile_demo_switch);
        demoBox = findViewById(R.id.profile_demo_box);
        demoDay = findViewById(R.id.profile_demo_day);
        demoTimeButton = findViewById(R.id.profile_demo_time);
        favsList = findViewById(R.id.profile_favs_list);

        ArrayAdapter<CharSequence> langAdapter = ArrayAdapter.createFromResource(
                this, R.array.language_options, android.R.layout.simple_spinner_item);
        langAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        languageSpinner.setAdapter(langAdapter);

        ArrayAdapter<CharSequence> dayAdapter = ArrayAdapter.createFromResource(
                this, R.array.days, android.R.layout.simple_spinner_item);
        dayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        demoDay.setAdapter(dayAdapter);

        // Cargar valores guardados
        nameField.setText(prefs.name());
        String lang = prefs.language();
        for (int i = 0; i < LANG_VALUES.length; i++) {
            if (LANG_VALUES[i].equals(lang)) {
                languageSpinner.setSelection(i);
            }
        }
        // Cambiar el idioma aquí lo aplica al momento a toda la app (sin tener que pulsar "Guardar").
        languageSpinner.setOnItemSelectedListener(new SimpleListener() {
            @Override
            void onPick(int position) {
                String chosen = LANG_VALUES[position];
                if (!chosen.equals(prefs.language())) {
                    saveDraft();
                    prefs.setLanguage(chosen);
                    prefs.setLanguageChosen(true);
                    recreate(); // esta pantalla ya se redibuja en el idioma nuevo; las demás, al volver a ellas
                }
            }
        });
        mobility.setChecked(prefs.reducedMobility());
        vision.setChecked(prefs.lowVision());
        gestures.setChecked(prefs.gestureControls());
        vibration.setChecked(prefs.vibration());
        selectedSubjects.addAll(prefs.subjects());
        selectedTheory.putAll(prefs.theoryGroups());
        selectedSubgroups.putAll(prefs.subgroups());
        updateSubjectsText();

        demoSwitch.setChecked(prefs.demoEnabled());
        demoBox.setVisibility(prefs.demoEnabled() ? View.VISIBLE : View.GONE);
        demoDay.setSelection(prefs.demoDay() - 1);
        demoMinutes = prefs.demoMinutes();
        updateDemoTimeText();
        demoSwitch.setOnCheckedChangeListener(
                (button, checked) -> demoBox.setVisibility(checked ? View.VISIBLE : View.GONE));

        findViewById(R.id.profile_subjects_button).setOnClickListener(v -> chooseSubjects());
        demoTimeButton.setOnClickListener(v -> new TimePickerDialog(this,
                (picker, hour, minute) -> {
                    demoMinutes = hour * 60 + minute;
                    updateDemoTimeText();
                }, demoMinutes / 60, demoMinutes % 60, true).show());
        findViewById(R.id.profile_save).setOnClickListener(v -> save());
        findViewById(R.id.profile_demo_maria).setOnClickListener(v -> applyDemo(DemoUsers.MARIA));
        findViewById(R.id.profile_demo_antonio).setOnClickListener(v -> applyDemo(DemoUsers.ANTONIO));

        // Datos para amigos (QR personal): un desplegable por categoría
        buildFavRows();
        findViewById(R.id.profile_my_qr).setOnClickListener(v -> {
            if (persist()) {
                startActivity(new Intent(this, MyQrActivity.class));
            }
        });
        findViewById(R.id.profile_my_friends).setOnClickListener(v -> {
            if (persist()) {
                startActivity(new Intent(this, FriendsActivity.class));
            }
        });
    }

    /** Registro de la demo: rellena el perfil con los datos personales de María o de Antonio. */
    private void applyDemo(String key) {
        DemoUsers demo = DemoUsers.get(key);
        if (demo == null) {
            return;
        }
        nameField.setError(null);
        nameField.setText(demo.name);
        selectedSubjects.clear();
        selectedTheory.clear();
        selectedSubgroups.clear();
        for (String[] s : demo.subjects) {
            selectedSubjects.add(s[0]);
            if (!s[1].isEmpty()) {
                selectedTheory.put(s[0], s[1]);
            }
            if (!s[2].isEmpty()) {
                selectedSubgroups.put(s[0], s[2]);
            }
        }
        updateSubjectsText();
        for (int i = 0; i < Friends.KEYS.length; i++) {
            int position = 0;
            for (String[] kv : demo.favorites) {
                if (kv[0].equals(Friends.KEYS[i])) {
                    position = Integer.parseInt(kv[1]) + 1;
                }
            }
            favSpinners[i].setSelection(position);
        }
        prefs.setDemoUser(key);
        saveDraft();
        toast(getString(R.string.demo_loaded, demo.name));
    }

    private void updateDemoTimeText() {
        demoTimeButton.setText(TimeProvider.format(demoMinutes));
    }

    private void updateSubjectsText() {
        rebuildSubgroupRows();
        if (selectedSubjects.isEmpty() || content == null) {
            subjectsText.setText(R.string.profile_no_subjects);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Content.Subject s : content.subjects) {
            if (selectedSubjects.contains(s.id)) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(Content.text(this, s.name));
            }
        }
        subjectsText.setText(sb.toString());
    }

    /**
     * Un bloque por cada asignatura elegida con grupos: primero el grupo de teoría (solo si hay turnos
     * de mañana y tarde) y debajo el subgrupo de prácticas, que depende del grupo de teoría.
     */
    private void rebuildSubgroupRows() {
        subgroupsList.removeAllViews();
        if (content == null) {
            subgroupsBox.setVisibility(View.GONE);
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        for (Content.Subject subject : content.subjects) {
            final String id = subject.id;
            final List<String> tracks = content.tracksOf(id);
            if (!selectedSubjects.contains(id)
                    || (tracks.isEmpty() && content.subgroupsOf(id, "").isEmpty())) {
                continue;
            }
            String name = Content.text(this, subject.name);
            View row = inflater.inflate(R.layout.item_subgroup, subgroupsList, false);
            ((TextView) row.findViewById(R.id.subgroup_subject)).setText(name);
            final Spinner practice = row.findViewById(R.id.subgroup_spinner);
            practice.setContentDescription(getString(R.string.subgroup_for, name));

            if (tracks.isEmpty()) {
                row.findViewById(R.id.subgroup_theory_spinner).setVisibility(View.GONE);
                selectedTheory.remove(id);
            } else {
                final Spinner theory = row.findViewById(R.id.subgroup_theory_spinner);
                // Dato de una versión anterior: solo había subgrupo (A2); el grupo de teoría se deduce de él.
                String stored = selectedSubgroups.get(id);
                if (!selectedTheory.containsKey(id) && stored != null && !stored.isEmpty()
                        && tracks.contains(stored.substring(0, 1))) {
                    selectedTheory.put(id, stored.substring(0, 1));
                }
                theory.setContentDescription(getString(R.string.theory_group_for, name));
                List<String> options = new ArrayList<>();
                options.add(getString(R.string.subgroup_none));
                for (String t : tracks) {
                    options.add(trackLabel(t));
                }
                setAdapter(theory, options);
                theory.setSelection(Math.max(0, tracks.indexOf(selectedTheory.get(id)) + 1));
                final Spinner practiceRef = practice;
                theory.setOnItemSelectedListener(new SimpleListener() {
                    @Override
                    void onPick(int position) {
                        String chosen = position == 0 ? "" : tracks.get(position - 1);
                        String before = selectedTheory.containsKey(id) ? selectedTheory.get(id) : "";
                        if (chosen.equals(before)) {
                            return;
                        }
                        if (chosen.isEmpty()) {
                            selectedTheory.remove(id);
                        } else {
                            selectedTheory.put(id, chosen);
                        }
                        // El subgrupo es de un grupo de teoría: si cambia el grupo, se elige de nuevo.
                        String sub = selectedSubgroups.get(id);
                        if (sub != null && (chosen.isEmpty() || !sub.startsWith(chosen))) {
                            selectedSubgroups.remove(id);
                        }
                        fillPractice(practiceRef, id);
                    }
                });
            }
            fillPractice(practice, id);
            subgroupsList.addView(row);
        }
        subgroupsBox.setVisibility(subgroupsList.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    /** Rellena el selector de subgrupos con los del grupo de teoría elegido (o todos si no hay). */
    private void fillPractice(Spinner spinner, final String subjectId) {
        String track = selectedTheory.containsKey(subjectId) ? selectedTheory.get(subjectId) : "";
        // En las asignaturas con turnos A/B, primero hay que elegir el grupo de teoría.
        boolean needsTheory = track.isEmpty() && !content.tracksOf(subjectId).isEmpty();
        final List<String> groups = needsTheory
                ? new ArrayList<String>() : content.subgroupsOf(subjectId, track);
        List<String> options = new ArrayList<>();
        options.add(getString(needsTheory ? R.string.profile_pick_theory_first : R.string.subgroup_none));
        options.addAll(groups);
        setAdapter(spinner, options);
        spinner.setEnabled(!needsTheory);
        spinner.setSelection(Math.max(0, groups.indexOf(selectedSubgroups.get(subjectId)) + 1));
        spinner.setOnItemSelectedListener(new SimpleListener() {
            @Override
            void onPick(int position) {
                if (position == 0) {
                    selectedSubgroups.remove(subjectId);
                } else {
                    selectedSubgroups.put(subjectId, groups.get(position - 1));
                }
            }
        });
    }

    private void setAdapter(Spinner spinner, List<String> options) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    /** "Grupo A (mañana)", "Grupo B (tarde)" o "Grupo X". */
    private String trackLabel(String track) {
        if ("A".equals(track)) {
            return getString(R.string.theory_group_a);
        }
        if ("B".equals(track)) {
            return getString(R.string.theory_group_b);
        }
        return getString(R.string.group_label, track);
    }

    /** Listener de selector que solo necesita saber la posición elegida. */
    private abstract static class SimpleListener implements AdapterView.OnItemSelectedListener {
        abstract void onPick(int position);

        @Override
        public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            onPick(position);
        }

        @Override
        public void onNothingSelected(AdapterView<?> parent) {
        }
    }

    /** Diálogo de selección múltiple con las asignaturas disponibles. */
    private void chooseSubjects() {
        if (content == null || content.subjects.isEmpty()) {
            toast(R.string.error_content);
            return;
        }
        final int n = content.subjects.size();
        String[] names = new String[n];
        final boolean[] checked = new boolean[n];
        for (int i = 0; i < n; i++) {
            Content.Subject s = content.subjects.get(i);
            String label = Content.text(this, s.name);
            names[i] = s.year > 0 ? s.year + "º · " + label : label;
            checked[i] = selectedSubjects.contains(s.id);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.profile_subjects)
                .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.ok, (dialog, which) -> {
                    selectedSubjects.clear();
                    for (int i = 0; i < n; i++) {
                        if (checked[i]) {
                            selectedSubjects.add(content.subjects.get(i).id);
                        }
                    }
                    updateSubjectsText();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ------------------------------------------------------------------ Datos para amigos

    /** Una fila por categoría: nombre a la izquierda y desplegable con las opciones a la derecha. */
    private void buildFavRows() {
        String[] labels = getResources().getStringArray(R.array.fav_categories);
        Map<String, String> saved = new HashMap<>();
        for (String[] kv : prefs.favorites()) {
            saved.put(kv[0], kv[1]);
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < Friends.KEYS.length; i++) {
            String key = Friends.KEYS[i];
            View row = inflater.inflate(R.layout.item_fav, favsList, false);
            ((TextView) row.findViewById(R.id.fav_label)).setText(labels[i]);
            Spinner spinner = row.findViewById(R.id.fav_spinner);
            spinner.setContentDescription(labels[i]);
            List<String> options = new ArrayList<>();
            options.add(getString(R.string.fav_none));
            for (String o : Friends.options(this, key)) {
                options.add(o);
            }
            setAdapter(spinner, options);
            // Lo guardado es el número de la opción; si no es válido (datos antiguos), queda sin elegir.
            int savedN = -1;
            try {
                savedN = Integer.parseInt(saved.containsKey(key) ? saved.get(key) : "-1");
            } catch (NumberFormatException e) {
                savedN = -1;
            }
            spinner.setSelection(savedN >= 0 && savedN < options.size() - 1 ? savedN + 1 : 0);
            favSpinners[i] = spinner;
            favsList.addView(row);
        }
    }

    /** Pares {categoría, número de opción} de los desplegables con algo elegido. */
    private List<String[]> collectFavs() {
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i < Friends.KEYS.length; i++) {
            int position = favSpinners[i].getSelectedItemPosition();
            if (position > 0) {
                out.add(new String[]{Friends.KEYS[i], String.valueOf(position - 1)});
            }
        }
        return out;
    }

    /** Guarda el perfil sin cerrar la pantalla. Devuelve false si falta el nombre. */
    private boolean persist() {
        String name = nameField.getText().toString().trim();
        if (name.isEmpty()) {
            nameField.setError(getString(R.string.profile_name_required));
            return false;
        }
        prefs.setName(name);
        saveDraft();
        prefs.setLanguage(LANG_VALUES[languageSpinner.getSelectedItemPosition()]);
        return true;
    }

    /**
     * Guarda lo que haya en pantalla (menos el idioma) sin exigir nombre: se usa al cambiar de idioma,
     * que reconstruye la pantalla, para no perder lo que el usuario ya había tocado.
     */
    private void saveDraft() {
        String name = nameField.getText().toString().trim();
        if (!name.isEmpty()) {
            prefs.setName(name);
        }
        prefs.setReducedMobility(mobility.isChecked());
        prefs.setLowVision(vision.isChecked());
        prefs.setGestureControls(gestures.isChecked());
        prefs.setVibration(vibration.isChecked());
        prefs.setSubjects(selectedSubjects);
        if (content != null) {
            for (Content.Subject subject : content.subjects) {
                // Solo se guardan los grupos de las asignaturas que sigue cursando.
                boolean mine = selectedSubjects.contains(subject.id);
                prefs.setTheoryGroup(subject.id, mine ? selectedTheory.get(subject.id) : "");
                prefs.setSubgroup(subject.id, mine ? selectedSubgroups.get(subject.id) : "");
            }
        }
        prefs.setDemoEnabled(demoSwitch.isChecked());
        prefs.setDemoDay(demoDay.getSelectedItemPosition() + 1);
        prefs.setDemoMinutes(demoMinutes);
        prefs.setFavorites(collectFavs());
    }

    private void save() {
        if (persist()) {
            toast(R.string.profile_saved);
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        if (firstRun && !prefs.hasProfile()) {
            // En el primer uso hay que identificarse antes de continuar.
            nameField.setError(getString(R.string.profile_name_required));
            return;
        }
        super.onBackPressed();
    }
}
