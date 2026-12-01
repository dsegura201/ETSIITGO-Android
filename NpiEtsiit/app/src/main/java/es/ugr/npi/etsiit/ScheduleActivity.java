package es.ugr.npi.etsiit;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Mi horario", día a día.
 *
 *  - Solo salen las asignaturas del perfil: las de su grupo de teoría (A mañana / B tarde, si lo hay)
 *    y, de las prácticas, solo las de su subgrupo (ver {@link MySchedule}).
 *  - Cabecera: selector de cuatrimestre (al abrir, el que corresponde al mes si el usuario tiene
 *    clases en él) y tira con los días de la semana; el punto indica que ese día hay clase.
 *  - Debajo, la línea de tiempo del día elegido: una tarjeta por clase con el color de su
 *    asignatura. La clase en curso muestra una barra de progreso.
 *  - Pulsar una tarjeta lleva al aula (guía con fotos).
 */
public class ScheduleActivity extends BaseActivity {
    private static final String STATE_TERM = "term";
    private static final String STATE_DAY = "day";
    private static final int[] SUBJECT_COLORS = {
            R.color.subject_0, R.color.subject_1, R.color.subject_2, R.color.subject_3,
            R.color.subject_4, R.color.subject_5, R.color.subject_6, R.color.subject_7};
    private static final Pattern ACRONYM = Pattern.compile("\\(([^)]+)\\)\\s*$");

    private Content content;
    private Set<String> subjects;
    private Map<String, String> theory;
    private Map<String, String> subgroups;
    private LinearLayout week;
    private LinearLayout timeline;
    private View dayHeader;
    private View tip;
    private View hero;
    private TextView dayTitle;
    private TextView dayCount;
    private TextView empty;
    private TextView note;
    private View chooseButton;
    private int term;
    private int selectedDay;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_schedule);
        enableUp();
        setTitle(R.string.home_schedule);
        if (getActionBar() != null) {
            getActionBar().setElevation(0);
        }

        content = Content.get(this);
        hero = findViewById(R.id.schedule_hero);
        week = findViewById(R.id.schedule_week);
        timeline = findViewById(R.id.schedule_days);
        dayHeader = findViewById(R.id.schedule_day_header);
        tip = findViewById(R.id.schedule_tip);
        dayTitle = findViewById(R.id.schedule_day_title);
        dayCount = findViewById(R.id.schedule_day_count);
        empty = findViewById(R.id.schedule_empty);
        note = findViewById(R.id.schedule_note);
        chooseButton = findViewById(R.id.schedule_choose);
        chooseButton.setOnClickListener(v -> startActivity(new Intent(this, ProfileActivity.class)));

        if (content == null) {
            showError(R.string.error_title, getString(R.string.error_content));
            return;
        }
        if (savedInstanceState != null) {
            term = savedInstanceState.getInt(STATE_TERM, 0);
            selectedDay = savedInstanceState.getInt(STATE_DAY, 0);
        }

        RadioGroup group = findViewById(R.id.term_group);
        group.setOnCheckedChangeListener((g, checkedId) -> {
            int chosen = checkedId == R.id.term_2 ? 2 : 1;
            if (subjects != null && chosen != term) {
                term = chosen;
                render();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content == null) {
            return;
        }
        // Se recarga al volver del perfil por si ha cambiado asignaturas o subgrupos.
        subjects = prefs.subjects();
        theory = prefs.theoryGroups();
        subgroups = prefs.subgroups();
        if (term == 0) {
            term = defaultTerm();
        }
        if (selectedDay == 0) {
            int today = TimeProvider.now(this).day;
            selectedDay = today <= 5 ? today : 1; // fin de semana: se abre el lunes
        }
        ((RadioButton) findViewById(term == 2 ? R.id.term_2 : R.id.term_1)).setChecked(true);
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TERM, term);
        outState.putInt(STATE_DAY, selectedDay);
    }

    /** Cuatrimestre en curso si el usuario tiene clases en él; si no, el otro. */
    private int defaultTerm() {
        int current = MySchedule.termForMonth(Calendar.getInstance().get(Calendar.MONTH));
        int other = current == 1 ? 2 : 1;
        if (!MySchedule.forTerm(content.lessons, subjects, theory, subgroups, current).isEmpty()) {
            return current;
        }
        return MySchedule.forTerm(content.lessons, subjects, theory, subgroups, other).isEmpty() ? current : other;
    }

    // ------------------------------------------------------------------ Pintado

    private void render() {
        empty.setVisibility(View.GONE);
        chooseButton.setVisibility(View.GONE);
        note.setVisibility(View.GONE);
        week.setVisibility(View.GONE);
        dayHeader.setVisibility(View.GONE);
        tip.setVisibility(View.GONE);
        timeline.removeAllViews();

        if (subjects.isEmpty()) {
            empty.setText(R.string.schedule_no_subjects);
            empty.setVisibility(View.VISIBLE);
            chooseButton.setVisibility(View.VISIBLE);
            return;
        }
        if (hasSubjectWithoutGroup()) {
            note.setText(R.string.schedule_pick_groups);
            note.setVisibility(View.VISIBLE);
        }
        List<Content.Lesson> mine = MySchedule.forTerm(content.lessons, subjects, theory, subgroups, term);
        if (mine.isEmpty()) {
            empty.setText(R.string.schedule_empty_term);
            empty.setVisibility(View.VISIBLE);
            return;
        }
        renderWeek(mine);
        renderDay(mine);
    }

    /** true si a alguna asignatura elegida le falta el grupo de teoría (si hay A/B) o el subgrupo de prácticas. */
    private boolean hasSubjectWithoutGroup() {
        for (String id : subjects) {
            if (!content.tracksOf(id).isEmpty() && !theory.containsKey(id)) {
                return true;
            }
            String track = theory.containsKey(id) ? theory.get(id) : "";
            if (!content.subgroupsOf(id, track).isEmpty() && !subgroups.containsKey(id)) {
                return true;
            }
        }
        return false;
    }

    /** Tira de días (L-V; hasta D si hay clases en fin de semana) con el día elegido en amarillo. */
    private void renderWeek(final List<Content.Lesson> mine) {
        week.removeAllViews();
        week.setVisibility(View.VISIBLE);
        int days = 5;
        for (Content.Lesson l : mine) {
            days = Math.max(days, l.day);
        }
        if (selectedDay > days) {
            selectedDay = 1;
        }
        String[] letters = getResources().getStringArray(R.array.days_short);
        LayoutInflater inflater = LayoutInflater.from(this);
        int today = TimeProvider.now(this).day;
        for (int d = 1; d <= days; d++) {
            final int day = d;
            int count = 0;
            for (Content.Lesson l : mine) {
                if (l.day == d) {
                    count++;
                }
            }
            boolean selected = d == selectedDay;
            View pill = inflater.inflate(R.layout.item_day, week, false);
            TextView label = pill.findViewById(R.id.day_name);
            View dot = pill.findViewById(R.id.day_dot);
            label.setText(letters[d - 1]);
            int fg = selected ? getColor(R.color.on_accent) : getColor(R.color.text_primary);
            label.setTextColor(fg);
            dot.setBackground(shape(fg, dp(3), 0, 0));
            dot.setVisibility(count > 0 ? View.VISIBLE : View.INVISIBLE);
            if (selected) {
                pill.setBackgroundResource(R.drawable.bg_day_selected);
            }
            pill.setSelected(selected);
            String name = TimeProvider.dayName(this, d);
            String classes = getResources().getQuantityString(R.plurals.schedule_classes, count, count);
            pill.setContentDescription(getString(R.string.schedule_day_cd, name + (d == today ? " · " + getString(R.string.today) : ""), classes));
            pill.setOnClickListener(v -> {
                selectedDay = day;
                renderWeek(mine);
                renderDay(mine);
            });
            week.addView(pill);
        }
    }

    /** Título del día, resumen y línea de tiempo con las clases del día elegido. */
    private void renderDay(List<Content.Lesson> mine) {
        timeline.removeAllViews();
        TimeProvider.Now now = TimeProvider.now(this);
        List<Content.Lesson> today = new ArrayList<>();
        int minutes = 0;
        for (Content.Lesson l : mine) {
            if (l.day == selectedDay) {
                today.add(l);
                minutes += l.end - l.start;
            }
        }
        String dayName = TimeProvider.dayName(this, selectedDay);
        dayTitle.setText(selectedDay == now.day ? getString(R.string.schedule_today, dayName) : dayName);
        dayHeader.setVisibility(View.VISIBLE);
        if (today.isEmpty()) {
            dayCount.setText("");
            empty.setText(R.string.schedule_no_classes_day);
            empty.setVisibility(View.VISIBLE);
            return;
        }
        empty.setVisibility(View.GONE);
        dayCount.setText(getString(R.string.schedule_count,
                getResources().getQuantityString(R.plurals.schedule_classes, today.size(), today.size()),
                duration(minutes)));
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < today.size(); i++) {
            timeline.addView(lessonView(inflater, today.get(i), now, i == today.size() - 1));
        }
        tip.setVisibility(View.VISIBLE);
    }

    private View lessonView(LayoutInflater inflater, final Content.Lesson l, TimeProvider.Now now,
                            boolean last) {
        View row = inflater.inflate(R.layout.item_lesson, timeline, false);
        Content.Subject subject = content.subject(l.subject);
        String fullName = subject == null ? l.subject : Content.text(this, subject.name);
        String subjectName = fullName.replaceAll("\\s*\\([^)]*\\)\\s*$", "");
        Matcher m = ACRONYM.matcher(fullName);
        String acronym = m.find() ? m.group(1) : l.subject.toUpperCase();
        int color = getColor(SUBJECT_COLORS[Math.max(0, content.subjects.indexOf(subject)) % SUBJECT_COLORS.length]);
        int tint = blend(color, Color.WHITE, 0.85f);
        int dark = blend(color, Color.BLACK, 0.5f);

        boolean practice = !l.group.isEmpty();
        String time = TimeProvider.format(l.start) + " – " + TimeProvider.format(l.end);
        String kind = practice ? getString(R.string.lesson_practice, l.group)
                : (l.track.isEmpty() ? getString(R.string.lesson_theory)
                : getString(R.string.lesson_theory_group, l.track));
        String room = placeName(content, l.room);
        Content.Teacher teacher = content.teacher(l.teacher);

        ((TextView) row.findViewById(R.id.lesson_time)).setText(TimeProvider.format(l.start));
        TextView chip = row.findViewById(R.id.lesson_chip);
        chip.setText(acronym);
        chip.setTextColor(dark);
        chip.setBackground(shape(tint, dp(12), 0, 0));
        ((TextView) row.findViewById(R.id.lesson_subject)).setText(subjectName);
        ((android.widget.ImageView) row.findViewById(R.id.lesson_kind_icon))
                .setImageResource(practice ? R.drawable.ic_lab : R.drawable.ic_school);
        ((TextView) row.findViewById(R.id.lesson_kind)).setText(kind);
        ((TextView) row.findViewById(R.id.lesson_room)).setText(room);
        if (teacher == null) {
            row.findViewById(R.id.lesson_teacher_row).setVisibility(View.GONE);
        } else {
            ((TextView) row.findViewById(R.id.lesson_teacher)).setText(teacher.name);
        }
        row.findViewById(R.id.lesson_bar).setBackground(shape(color, dp(3), 0, 0));
        if (last) {
            row.findViewById(R.id.lesson_line).setVisibility(View.INVISIBLE);
        }

        // Estado respecto a la hora actual (solo si el día elegido es hoy).
        TextView status = row.findViewById(R.id.lesson_status);
        View dot = row.findViewById(R.id.lesson_dot);
        View card = row.findViewById(R.id.lesson_card);
        String stateText = "";
        int green = getColor(R.color.noise_quiet);
        if (l.day == now.day && now.minutes >= l.end) {
            status.setText(R.string.schedule_done);
            stateText = status.getText().toString();
            dot.setBackground(shape(getColor(R.color.card_stroke), dp(7), 0, 0));
            row.setAlpha(0.6f);
        } else if (l.day == now.day && now.minutes >= l.start) {
            stateText = getString(R.string.schedule_now);
            status.setText(stateText);
            status.setTextColor(green);
            status.setTypeface(status.getTypeface(), android.graphics.Typeface.BOLD);
            status.setCompoundDrawablesWithIntrinsicBounds(shape(green, dp(4), 0, 0, dp(8)), null, null, null);
            dot.setBackground(shape(green, dp(7), dp(3), blend(green, Color.WHITE, 0.75f)));
            int percent = (now.minutes - l.start) * 100 / (l.end - l.start);
            row.findViewById(R.id.lesson_progress_box).setVisibility(View.VISIBLE);
            ProgressBar bar = row.findViewById(R.id.lesson_progress);
            bar.setProgress(percent);
            bar.setProgressTintList(ColorStateList.valueOf(green));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(blend(green, Color.WHITE, 0.8f)));
            TextView remaining = row.findViewById(R.id.lesson_remaining);
            remaining.setTextColor(blend(green, Color.BLACK, 0.4f));
            remaining.setText(getString(R.string.schedule_remaining,
                    duration(l.end - now.minutes), TimeProvider.format(l.end)));
        } else {
            if (l.day == now.day) {
                stateText = getString(R.string.schedule_in, duration(l.start - now.minutes));
                status.setText(stateText);
            }
            dot.setBackground(shape(Color.WHITE, dp(7), dp(2), color));
        }
        card.setContentDescription(getString(R.string.schedule_lesson_cd, subjectName,
                time + (stateText.isEmpty() ? "" : ", " + stateText), kind, room));
        card.setOnClickListener(v -> openPlace(l.room));
        return row;
    }

    // ------------------------------------------------------------------ Utilidades

    /** "45 min", "2 h", "1 h 36 min". */
    private String duration(int minutes) {
        int h = minutes / 60;
        int m = minutes % 60;
        if (h == 0) {
            return getString(R.string.duration_m, m);
        }
        return m == 0 ? getString(R.string.duration_h, h) : getString(R.string.duration_hm, h, m);
    }

    private static int blend(int color, int with, float amount) {
        int r = Math.round(Color.red(color) * (1 - amount) + Color.red(with) * amount);
        int g = Math.round(Color.green(color) * (1 - amount) + Color.green(with) * amount);
        int b = Math.round(Color.blue(color) * (1 - amount) + Color.blue(with) * amount);
        return Color.rgb(r, g, b);
    }

    private static GradientDrawable shape(int fill, int radiusPx, int strokePx, int strokeColor) {
        return shape(fill, radiusPx, strokePx, strokeColor, 0);
    }

    /** Rectángulo redondeado (o círculo si el radio es grande) de un color, con borde opcional. */
    private static GradientDrawable shape(int fill, int radiusPx, int strokePx, int strokeColor, int sizePx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            d.setStroke(strokePx, strokeColor);
        }
        if (sizePx > 0) {
            d.setSize(sizePx, sizePx);
        }
        return d;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
