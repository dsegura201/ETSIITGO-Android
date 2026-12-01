package es.ugr.npi.etsiit;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import java.util.Set;

/**
 * Pantalla principal (diseño "Fachada"). Funciones:
 *  - Cabecera con la fachada de la ETSIIT, saludo y avatar (abre el perfil).
 *  - Buscador (abre la lista de lugares), tarjeta de "próxima clase" (asignatura, aula y hora
 *    según el perfil) y los accesos: escanear QR, horario, profesores, servicios, eventos, ruido,
 *    cómo llegar y planos.
 *  - Pastilla de ubicación en la cabecera: solo dice si estás en la ETSIIT o no (fuera, al tocarla
 *    se abren las rutas para llegar). No se muestra en ningún otro sitio.
 */
public class MainActivity extends BaseActivity {
    private static final int REQ_LOCATION = 10;

    private Content content;

    private TextView greeting;
    private TextView avatar;
    private TextView nextLabel;
    private TextView nextTitle;
    private TextView nextDetail;

    private TextView friendsSummary;
    private LocationChip locationChip;
    private boolean profilePromptLaunched;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        content = Content.get(this);
        if (content == null) {
            // El fichero de contenido está dañado o falta: no se puede continuar.
            new AlertDialog.Builder(this)
                    .setTitle(R.string.error_title)
                    .setMessage(R.string.error_content)
                    .setCancelable(false)
                    .setPositiveButton(R.string.ok, (d, w) -> finish())
                    .show();
            return;
        }

        // La cabecera azul llega hasta arriba, bajo la barra de estado (iconos claros).
        Ui.edgeToEdge(this, findViewById(R.id.home_header), false);

        greeting = findViewById(R.id.greeting);
        avatar = findViewById(R.id.avatar);
        nextLabel = findViewById(R.id.next_label);
        nextTitle = findViewById(R.id.next_title);
        nextDetail = findViewById(R.id.next_detail);
        friendsSummary = findViewById(R.id.friends_summary);
        locationChip = new LocationChip(this, content, findViewById(R.id.status_chip),
                (TextView) findViewById(R.id.status), findViewById(R.id.status_dot),
                () -> requestWithRationale(new String[]{
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION},
                        REQ_LOCATION, R.string.rationale_location));

        bind(R.id.card_navigate, v -> startActivity(browse(BrowseActivity.MODE_PLACES)));
        bind(R.id.card_scan, v -> startActivity(new Intent(this, ScanActivity.class)));
        bind(R.id.card_floors, v -> startActivity(new Intent(this, FloorMapsActivity.class)
                .putExtra(FloorMapsActivity.EXTRA_FLOOR, prefs.floor())));
        bind(R.id.card_teachers, v -> startActivity(browse(BrowseActivity.MODE_TEACHERS)));
        bind(R.id.card_services, v -> startActivity(browse(BrowseActivity.MODE_SERVICES)));
        bind(R.id.card_events, v -> startActivity(browse(BrowseActivity.MODE_EVENTS)));
        bind(R.id.card_outside, v -> startActivity(browse(BrowseActivity.MODE_OUTSIDE)));
        bind(R.id.card_next, v -> openNextClass());
        bind(R.id.card_noise, v -> startActivity(new Intent(this, NoiseActivity.class)));
        bind(R.id.card_schedule, v -> startActivity(new Intent(this, ScheduleActivity.class)));
        bind(R.id.avatar, v -> openProfile());
        bind(R.id.card_friends, v -> startActivity(new Intent(this, FriendsActivity.class)));
        bind(R.id.home_my_qr, v -> startActivity(new Intent(this, MyQrActivity.class)));
    }

    private void bind(int id, View.OnClickListener listener) {
        findViewById(id).setOnClickListener(listener);
    }

    private void openProfile() {
        startActivity(new Intent(this, ProfileActivity.class));
    }

    private Intent browse(int mode) {
        return new Intent(this, BrowseActivity.class).putExtra(BrowseActivity.EXTRA_MODE, mode);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content == null) {
            return;
        }
        // Primer uso: pedir identificación (nombre y preferencias).
        if (!prefs.hasProfile()) {
            if (!profilePromptLaunched) {
                profilePromptLaunched = true;
                // Primero el idioma (pantalla de bienvenida) y después el perfil.
                if (prefs.languageChosen()) {
                    startActivity(new Intent(this, ProfileActivity.class)
                            .putExtra(ProfileActivity.EXTRA_FIRST_RUN, true));
                } else {
                    startActivity(new Intent(this, WelcomeActivity.class));
                }
            }
            return;
        }
        greeting.setText(getString(R.string.home_hello_name, prefs.name()));
        avatar.setText(initials(prefs.name()));
        updateNextCard();
        updateFriendsCard();
        locationChip.start();
    }

    @Override
    protected void onPause() {
        if (locationChip != null) {
            locationChip.stop();
        }
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_LOCATION) {
            return;
        }
        if (allGranted(grantResults) || LocationHelper.hasPermission(this)) {
            locationChip.start();
        } else if (!shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            // El usuario marcó "no volver a preguntar": solo puede cambiarlo en los ajustes.
            showPermissionDenied(R.string.permission_location_denied);
        } else {
            toast(R.string.permission_location_denied_short);
        }
    }

    /** Iniciales para el avatar: primera letra del primer y del último nombre ("David Segura" -> "DS"). */
    static String initials(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "?";
        }
        String[] parts = name.trim().split("\\s+");
        String first = parts[0].substring(0, 1);
        String last = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
        return (first + last).toUpperCase();
    }

    /** Línea de la tarjeta de amigos: cuántos tienes y los primeros nombres (o invitación a añadir). */
    private void updateFriendsCard() {
        java.util.List<Friends.Card> all = new Friends(this).list();
        if (all.isEmpty()) {
            friendsSummary.setText(R.string.friends_home_none);
            return;
        }
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < all.size() && i < 3; i++) {
            if (i > 0) {
                names.append(", ");
            }
            names.append(all.get(i).name);
        }
        friendsSummary.setText(getString(all.size() == 1 ? R.string.friends_home_one : R.string.friends_home_many,
                all.size(), names.toString()));
    }

    // ------------------------------------------------------------------ Próxima clase

    /** Rellena la tarjeta de la parte superior con la siguiente clase de las asignaturas del perfil. */
    private void updateNextCard() {
        Set<String> mySubjects = prefs.subjects();
        nextLabel.setText(R.string.next_class);
        if (mySubjects.isEmpty()) {
            nextTitle.setText(R.string.next_card_pick_title);
            nextDetail.setText(R.string.next_card_pick_detail);
            return;
        }
        TimeProvider.Now now = TimeProvider.now(this);
        Content.Lesson lesson = content.nextLessonFor(mySubjects, prefs.theoryGroups(), prefs.subgroups(), now);
        if (lesson == null) {
            nextTitle.setText(R.string.next_card_none_title);
            nextDetail.setText(R.string.next_card_none_detail);
            return;
        }
        Content.Subject subject = content.subject(lesson.subject);
        String subjectName = lessonName(subject, lesson);
        nextTitle.setText(getString(R.string.next_card_room, subjectName, placeName(content, lesson.room)));
        nextDetail.setText(getString(R.string.next_card_time,
                TimeProvider.format(lesson.start), TimeProvider.format(lesson.end)));
        int minutesLeft = lesson.start - now.minutes;
        if (lesson.day == now.day && minutesLeft > 0 && minutesLeft < 120) {
            nextLabel.setText(getString(R.string.next_label_in_min, minutesLeft));
        } else if (lesson.day == now.day) {
            nextLabel.setText(R.string.next_label_today);
        } else {
            nextLabel.setText(getString(R.string.next_label_day, TimeProvider.dayName(this, lesson.day)));
        }
    }

    /** Calcula la siguiente clase del usuario (según las asignaturas de su perfil) y abre su aula. */
    private void openNextClass() {
        Set<String> mySubjects = prefs.subjects();
        if (mySubjects.isEmpty()) {
            toast(R.string.next_class_no_subjects);
            startActivity(new Intent(this, ProfileActivity.class));
            return;
        }
        TimeProvider.Now now = TimeProvider.now(this);
        Content.Lesson lesson = content.nextLessonFor(mySubjects, prefs.theoryGroups(), prefs.subgroups(), now);
        if (lesson == null) {
            toast(R.string.next_class_none);
            return;
        }
        // La ficha del aula ya muestra el lugar y la planta; desde ella se empieza la guía.
        openPlace(lesson.room);
    }

    /** "Asignatura" o, si es una práctica, "Asignatura (A2)". */
    private String lessonName(Content.Subject subject, Content.Lesson lesson) {
        String name = subject == null ? lesson.subject : Content.text(this, subject.name);
        return lesson.group.isEmpty() ? name : name + " (" + lesson.group + ")";
    }
}
