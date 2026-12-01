package es.ugr.npi.etsiit;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import java.util.List;

/**
 * Información de un aula (la que se obtiene al escanear su QR): qué clase hay AHORA,
 * cuál es la siguiente y el horario completo del día. Depende de la hora (o de la hora
 * simulada si el modo demo está activado en el perfil).
 */
public class RoomInfoActivity extends BaseActivity {
    public static final String EXTRA_ROOM_ID = "room_id";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_room_info);
        enableUp();

        final Content content = Content.get(this);
        final String roomId = getIntent().getStringExtra(EXTRA_ROOM_ID);
        final Content.Place room = content == null ? null : content.place(roomId);
        if (room == null) {
            showError(R.string.error_title, getString(R.string.qr_unknown));
            return;
        }
        setTitle(R.string.room_info);

        TimeProvider.Now now = TimeProvider.now(this);

        ((TextView) findViewById(R.id.room_name)).setText(Content.text(this, room.name));
        Content.Floor floor = content.floor(room.floor);
        ((TextView) findViewById(R.id.room_floor)).setText(
                floor == null ? "" : Content.text(this, floor.name));
        String info = Content.text(this, room.info);
        TextView infoView = findViewById(R.id.room_info);
        infoView.setText(info);
        infoView.setVisibility(info.isEmpty() ? View.GONE : View.VISIBLE);

        TextView demoNote = findViewById(R.id.room_demo_note);
        if (now.demo) {
            demoNote.setText(getString(R.string.demo_time_note,
                    TimeProvider.dayName(this, now.day), TimeProvider.format(now.minutes)));
            demoNote.setVisibility(View.VISIBLE);
        }

        // Clase actual
        TextView current = findViewById(R.id.room_current);
        Content.Lesson lesson = content.currentLesson(room.id, now);
        current.setText(lesson == null
                ? getString(R.string.room_no_class_now)
                : describe(content, lesson));

        // Siguiente clase de hoy
        TextView nextView = findViewById(R.id.room_next);
        Content.Lesson nextLesson = content.nextLesson(room.id, now);
        nextView.setText(nextLesson == null
                ? getString(R.string.room_no_more_today)
                : describe(content, nextLesson));

        // Horario completo del día
        TextView today = findViewById(R.id.room_today);
        List<Content.Lesson> all = content.lessonsOn(room.id, now.day);
        if (all.isEmpty()) {
            today.setText(R.string.room_no_classes_today);
        } else {
            StringBuilder sb = new StringBuilder();
            for (Content.Lesson l : all) {
                sb.append(describe(content, l)).append("\n\n");
            }
            today.setText(sb.toString().trim());
        }

        findViewById(R.id.room_go).setOnClickListener(v -> openPlace(room.id));
        findViewById(R.id.room_map).setOnClickListener(v -> {
            Intent i = new Intent(this, FloorMapsActivity.class);
            i.putExtra(FloorMapsActivity.EXTRA_FLOOR, room.floor);
            startActivity(i);
        });
    }

    /** "08:30–10:30 · Asignatura · Grupo A · Profesor". */
    private String describe(Content content, Content.Lesson l) {
        Content.Subject subject = content.subject(l.subject);
        Content.Teacher teacher = content.teacher(l.teacher);
        StringBuilder sb = new StringBuilder();
        sb.append(TimeProvider.format(l.start)).append('–').append(TimeProvider.format(l.end));
        sb.append(" · ").append(subject == null ? l.subject : Content.text(this, subject.name));
        if (!l.group.isEmpty()) {
            sb.append(" · ").append(getString(R.string.group_label, l.group));
        }
        if (teacher != null) {
            sb.append("\n").append(teacher.name);
        }
        return sb.toString();
    }
}
