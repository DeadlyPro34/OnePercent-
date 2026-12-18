package com.onepercent.tracker;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = 0xff000f12;
    private static final int SURFACE = 0xff191d24;
    private static final int SURFACE_2 = 0xff242a31;
    private static final int LIME = 0xffa3e635;
    private static final int WHITE = 0xfff5f5f5;
    private static final int MUTED = 0xff92989e;
    private static final int DIM = 0xff5a6268;

    private android.content.SharedPreferences prefs;
    private LinearLayout page;
    private LinearLayout content;
    private TextView liveSteps;
    private TextView liveKm;
    private TextView liveCal;
    private TextView liveGoal;
    private StepChart stepChart;
    private TextView timerLabel;
    private ScrollView scrollView;
    private String lastRenderedTab = "";
    private LocalDate selectedDate = LocalDate.now();
    private LocalDate observedToday = LocalDate.now();
    private String tab = "Home";
    private String exercise = "Barbell squat";
    private int reps = 7;
    private int weight = 55;
    private int dropSets = 0;
    private long workoutStartedAt;
    private long workoutAccumMs;
    private boolean workoutRunning;
    private final Handler handler = new Handler();
    private final String[] defaultHabits = { "Move your body", "Study", "Drink water", "Read", "Skincare" };

    private final Runnable clock = new Runnable() {
        @Override
        public void run() {
            LocalDate now = LocalDate.now();
            if (!now.equals(observedToday)) {
                if (selectedDate.equals(observedToday) && tab.equals("Home"))
                    selectedDate = now;
                observedToday = now;
            }
            int steps = value(selectedDate, "steps");
            if (liveSteps != null)
                liveSteps.setText(String.format(Locale.getDefault(), "%s", formatNumber(steps)));
            if (liveKm != null)
                liveKm.setText(String.format(Locale.US, "%.1f", steps * 0.000762));
            if (liveCal != null)
                liveCal.setText(formatNumber(Math.round(steps * 0.04f)));
            if (liveGoal != null)
                liveGoal.setText(formatNumber(steps) + " / " + formatNumber(stepGoal()));
            if (stepChart != null)
                stepChart.invalidate();
            if (timerLabel != null && workoutRunning) {
                long elapsed = Math.max(0, (workoutAccumMs + (System.currentTimeMillis() - workoutStartedAt)) / 1000L);
                timerLabel.setText(String.format(Locale.US, "%02d:%02d", elapsed / 60, elapsed % 60));
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("life", MODE_PRIVATE);
        workoutRunning = prefs.getBoolean("workout:running", false);
        workoutStartedAt = prefs.getLong("workout:startedAt", 0L);
        workoutAccumMs = prefs.getLong("workout:accumMs", 0L);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= 29)
            getWindow().setNavigationBarContrastEnforced(false);
        render();
        handler.post(clock);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(clock);
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == 4 && grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED)
            startStepsService();
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private String key(LocalDate d, String name) {
        return d + ":" + name;
    }

    private int value(LocalDate d, String name) {
        return prefs.getInt(key(d, name), 0);
    }

    private void putValue(LocalDate d, String name, int number) {
        prefs.edit().putInt(key(d, name), Math.max(0, number)).apply();
    }

    private void addValue(String name, int amount) {
        putValue(selectedDate, name, value(selectedDate, name) + amount);
        render();
    }

    private String formatNumber(int n) {
        return String.format(Locale.US, "%,d", n);
    }

    private LinearLayout vertical() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout horizontal() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private GradientDrawable shape(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private GradientDrawable stroke(int color, float radius, int strokeColor, float strokeWidth) {
        GradientDrawable drawable = shape(color, radius);
        drawable.setStroke(dp(strokeWidth), strokeColor);
        return drawable;
    }

    private TextView text(String value, float size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        view.setIncludeFontPadding(false);
        return view;
    }

    private TextView bold(String value, float size, int color) {
        TextView view = text(value, size, color);
        view.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        view.setLetterSpacing(0.015f);
        return view;
    }

    private void render() {
        int savedY = (scrollView != null) ? scrollView.getScrollY() : 0;
        liveSteps = null;
        liveKm = null;
        liveCal = null;
        liveGoal = null;
        stepChart = null;
        timerLabel = null;
        page = vertical();
        page.setBackgroundColor(BG);
        page.setPadding(dp(18), dp(8), dp(18), dp(8));
        setContentView(page);
        page.addView(topBar(), new LinearLayout.LayoutParams(-1, dp(60)));
        scrollView = new ScrollView(this);
        scrollView.setClipToPadding(false);
        scrollView.setFillViewport(false);
        content = vertical();
        content.setPadding(0, dp(8), 0, dp(18));
        scrollView.addView(content, new ScrollView.LayoutParams(-1, -2));
        page.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(bottomNav(), new LinearLayout.LayoutParams(-1, dp(76)));
        switch (tab) {
            case "Calendar":
                calendarScreen();
                break;
            case "Log":
                workoutScreen();
                break;
            case "Insights":
                insightsScreen();
                break;
            case "Settings":
                settingsScreen();
                break;
            default:
                homeScreen();
                break;
        }
        if (tab.equals(lastRenderedTab)) {
            scrollView.post(() -> scrollView.scrollTo(0, savedY));
        }
        lastRenderedTab = tab;
    }

    private View topBar() {
        LinearLayout bar = horizontal();
        LinearLayout mark = horizontal();
        TextView logo = bold("1%", 30, LIME);
        logo.setPadding(0, 0, dp(10), 0);
        mark.addView(logo);
        LinearLayout brandCopy = vertical();
        brandCopy.addView(bold("BETTER EVERY DAY", 15, WHITE));
        brandCopy.addView(text("Small wins, every day", 11, MUTED));
        mark.addView(brandCopy);
        bar.addView(mark, new LinearLayout.LayoutParams(0, -2, 1));
        TextView avatar = bold("A", 17, BG);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(shape(LIME, 24));
        bar.addView(avatar, new LinearLayout.LayoutParams(dp(42), dp(42)));
        return bar;
    }

    private View bottomNav() {
        LinearLayout nav = horizontal();
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(dp(6), dp(6), dp(6), dp(6));
        nav.setBackground(shape(SURFACE, 28));
        String[] labels = { "Home", "Calendar", "Insights", "Settings" };
        String[] icons = { "⌂", "▦", "⌁", "⚙" };
        for (int i = 0; i < labels.length; i++) {
            final String destination = labels[i];
            boolean active = tab.equals(destination);
            LinearLayout item = vertical();
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(4), dp(4), dp(4), dp(2));
            TextView icon = bold(icons[i], i == 2 ? 25 : 22, active ? BG : MUTED);
            icon.setGravity(Gravity.CENTER);
            if (active)
                icon.setBackground(shape(LIME, 18));
            item.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(34)));
            TextView caption = bold(labels[i], 10, active ? LIME : MUTED);
            caption.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams captionLp = new LinearLayout.LayoutParams(-1, -2);
            captionLp.topMargin = dp(4);
            item.addView(caption, captionLp);
            item.setClickable(true);
            item.setOnClickListener(v -> {
                tab = destination;
                if ("Home".equals(destination))
                    selectedDate = LocalDate.now();
                render();
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return nav;
    }

    private LinearLayout card() {
        LinearLayout view = vertical();
        view.setPadding(dp(16), dp(15), dp(16), dp(15));
        view.setBackground(shape(SURFACE, 22));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14);
        content.addView(view, lp);
        return view;
    }

    private void section(String title, String action, Runnable onAction) {
        LinearLayout line = horizontal();
        TextView label = bold(title, 20, WHITE);
        line.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        if (action != null) {
            TextView cta = bold(action, 13, LIME);
            cta.setPadding(dp(8), dp(8), 0, dp(8));
            if (onAction != null)
                cta.setOnClickListener(v -> onAction.run());
            line.addView(cta);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(5);
        lp.bottomMargin = dp(11);
        content.addView(line, lp);
    }

    private void tapAnim(View v, Runnable run) {
        v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60).withEndAction(() -> {
            v.animate().scaleX(1f).scaleY(1f).setDuration(80).start();
            if (run != null)
                run.run();
        }).start();
    }

    private TextView pill(String label, boolean selected, Runnable action) {
        TextView view = bold(label, 12, selected ? BG : MUTED);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14), dp(10), dp(14), dp(10));
        view.setBackground(shape(selected ? LIME : SURFACE_2, 20));
        view.setOnClickListener(v -> tapAnim(v, action));
        return view;
    }

    private void homeScreen() {
        dateStrip();
        LinearLayout hero = card();
        LinearLayout header = horizontal();
        LinearLayout greeting = vertical();
        greeting.addView(bold(greeting(), 14, LIME));
        greeting.addView(bold("Your daily progress", 21, WHITE));
        header.addView(greeting, new LinearLayout.LayoutParams(0, -2, 1));
        TextView streak = bold("✦  " + streakCount() + " day streak", 12, LIME);
        streak.setGravity(Gravity.CENTER);
        streak.setPadding(dp(10), dp(8), dp(10), dp(8));
        streak.setBackground(shape(0xff29351c, 16));
        header.addView(streak);
        hero.addView(header);

        LinearLayout progressRow = horizontal();
        ProgressRing ring = new ProgressRing(this, completed(selectedDate), habitList().size());
        LinearLayout.LayoutParams ringLp = new LinearLayout.LayoutParams(dp(132), dp(132));
        ringLp.topMargin = dp(18);
        ringLp.bottomMargin = dp(10);
        progressRow.addView(ring, ringLp);
        LinearLayout message = vertical();
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(0, -2, 1);
        msgLp.leftMargin = dp(16);
        message.setLayoutParams(msgLp);
        TextView sparkle = bold("Progress looks good", 17, WHITE);
        sparkle.setPadding(0, 0, 0, dp(6));
        message.addView(sparkle);
        TextView quote = text("Stay consistent, not extreme. One small win at a time.", 13, MUTED);
        quote.setLineSpacing(dp(3), 1f);
        message.addView(quote);
        progressRow.addView(message);
        hero.addView(progressRow);
        LinearLayout quick = horizontal();
        quick.setPadding(0, dp(8), 0, 0);
        quick.addView(stat("" + completed(selectedDate), "habits done"), new LinearLayout.LayoutParams(0, -2, 1));
        quick.addView(stat(formatNumber(value(selectedDate, "water")), "ml water"),
                new LinearLayout.LayoutParams(0, -2, 1));
        quick.addView(stat(formatNumber(value(selectedDate, "study")), "study min"),
                new LinearLayout.LayoutParams(0, -2, 1));
        hero.addView(quick);

        section("Recent activities", null, null);
        stepsCard();
        section("Today’s habits", "See all", () -> {
            tab = "Calendar";
            render();
        });
        habitCard();
        section("Daily targets", "Edit", () -> {
            tab = "Settings";
            render();
        });
        metricCard("Water", "water", "ml", "＋", 250);
        metricCard("Study", "study", "min", "▤", 25);
        metricCard("Sleep", "sleep", "min", "◒", 30);
        section("Quick notes", null, null);
        logCard("Journal", "Notes / mood / energy");
        logCard("Medication", "Medicine / taken or missed");
    }

    private String greeting() {
        int hour = java.time.LocalTime.now().getHour();
        if (hour < 12)
            return "GOOD MORNING";
        if (hour < 17)
            return "GOOD AFTERNOON";
        return "GOOD EVENING";
    }

    private LinearLayout stat(String amount, String label) {
        LinearLayout box = vertical();
        box.setPadding(0, 0, dp(4), 0);
        box.addView(bold(amount, 19, WHITE));
        box.addView(text(label.toUpperCase(Locale.US), 9, MUTED));
        return box;
    }

    private void dateStrip() {
        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setHorizontalScrollBarEnabled(false);
        LinearLayout days = horizontal();
        days.setPadding(0, dp(6), 0, dp(12));
        for (int offset = -2; offset <= 2; offset++) {
            LocalDate day = LocalDate.now().plusDays(offset);
            boolean selected = selectedDate.equals(day);
            LinearLayout item = vertical();
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(13), dp(9), dp(13), dp(9));
            item.setBackground(selected ? shape(LIME, 24) : shape(BG, 24));
            item.addView(text(day.format(DateTimeFormatter.ofPattern("EEE", Locale.US)).toUpperCase(Locale.US), 9,
                    selected ? BG : MUTED));
            item.addView(bold(day.getDayOfMonth() + "", 17, selected ? BG : WHITE));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(56));
            lp.rightMargin = dp(8);
            days.addView(item, lp);
            item.setOnClickListener(v -> {
                selectedDate = day;
                render();
            });
        }
        TextView drop = pill("Daily  ▾", false, () -> chooseRange());
        days.addView(drop, new LinearLayout.LayoutParams(-2, dp(42)));
        horizontal.addView(days);
        content.addView(horizontal);
    }

    private void stepsCard() {
        LinearLayout card = card();
        LinearLayout header = horizontal();
        TextView steps = bold("⌁  Steps", 18, WHITE);
        header.addView(steps, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(pill("Weekly  ▾", false, () -> chooseRange()));
        card.addView(header);
        LinearLayout stats = horizontal();
        stats.setPadding(0, dp(15), 0, dp(8));
        LinearLayout stepBox = stepStat(formatNumber(value(selectedDate, "steps")), "Steps");
        liveSteps = (TextView) stepBox.getChildAt(0);
        stats.addView(stepBox, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout kmBox = stepStat(String.format(Locale.US, "%.1f", value(selectedDate, "steps") * 0.000762), "Km");
        liveKm = (TextView) kmBox.getChildAt(0);
        stats.addView(kmBox, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout calBox = stepStat(formatNumber(Math.round(value(selectedDate, "steps") * 0.04f)), "Cal");
        liveCal = (TextView) calBox.getChildAt(0);
        stats.addView(calBox, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(stats);
        stepChart = new StepChart(this);
        card.addView(stepChart, new LinearLayout.LayoutParams(-1, dp(112)));
        LinearLayout controls = horizontal();
        LinearLayout.LayoutParams controlLp = new LinearLayout.LayoutParams(-1, dp(42));
        controlLp.topMargin = dp(10);
        boolean tracking = prefs.getBoolean("steps:tracking", false);
        controls.addView(action(tracking ? "TRACKING ON" : "START TRACKING", !tracking, () -> startSteps()),
                new LinearLayout.LayoutParams(0, dp(42), 1));
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(0, dp(42), 1);
        stopLp.leftMargin = dp(8);
        controls.addView(action("STOP", tracking, () -> stopSteps()), stopLp);
        card.addView(controls, controlLp);
        LinearLayout track = horizontal();
        track.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Daily goal", 12, MUTED);
        track.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        liveGoal = text(formatNumber(value(selectedDate, "steps")) + " / " + formatNumber(stepGoal()), 12, WHITE);
        track.addView(liveGoal);
        card.addView(track);
    }

    private void startSteps() {
        android.hardware.SensorManager manager = getSystemService(android.hardware.SensorManager.class);
        if (manager == null || manager.getDefaultSensor(android.hardware.Sensor.TYPE_STEP_COUNTER) == null) {
            Toast.makeText(this, "Step counter sensor unavailable", Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 29
                && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.ACTIVITY_RECOGNITION }, 4);
            return;
        }
        startStepsService();
    }

    private void startStepsService() {
        startForegroundService(new Intent(this, Steps.class));
        prefs.edit().putBoolean("steps:tracking", true).apply();
        Toast.makeText(this, "Step tracking started", Toast.LENGTH_SHORT).show();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, 5);
        }
        render();
    }

    private void stopSteps() {
        stopService(new Intent(this, Steps.class));
        prefs.edit().putBoolean("steps:tracking", false).apply();
        Toast.makeText(this, "Step tracking stopped", Toast.LENGTH_SHORT).show();
        render();
    }

    private LinearLayout stepStat(String amount, String label) {
        LinearLayout box = vertical();
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, 0, dp(8), 0);
        box.addView(bold(amount, 16, WHITE));
        TextView caption = text(label, 10, MUTED);
        caption.setPadding(0, dp(4), 0, 0);
        box.addView(caption);
        return box;
    }

    private void habitCard() {
        LinearLayout card = card();
        ArrayList<String> habits = habitList();
        for (int i = 0; i < habits.size(); i++) {
            String habit = habits.get(i);
            String habitKey = key(selectedDate, "habit:" + habit);
            boolean done = prefs.getBoolean(habitKey, false);
            LinearLayout row = horizontal();
            TextView check = bold(done ? "✓" : "○", 21, done ? BG : DIM);
            check.setGravity(Gravity.CENTER);
            check.setBackground(shape(done ? LIME : SURFACE_2, 20));
            row.addView(check, new LinearLayout.LayoutParams(dp(38), dp(38)));
            LinearLayout copy = vertical();
            TextView title = bold(habit, 15, done ? MUTED : WHITE);
            copy.addView(title);
            copy.addView(text(habitSubtitle(habit), 10, MUTED));
            LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, -2, 1);
            copyLp.leftMargin = dp(12);
            row.addView(copy, copyLp);
            TextView arrow = text("›", 23, MUTED);
            row.addView(arrow);
            row.setPadding(0, dp(5), 0, dp(5));
            row.setOnClickListener(v -> {
                prefs.edit().putBoolean(habitKey, !prefs.getBoolean(habitKey, false)).apply();
                render();
            });
            card.addView(row);
            if (i < habits.size() - 1)
                divider(card);
        }
        LinearLayout add = horizontal();
        TextView plus = bold("＋  Add a habit", 14, LIME);
        plus.setPadding(0, dp(14), 0, dp(4));
        plus.setOnClickListener(v -> entry("New daily habit", null, value -> {
            if (!habitList().contains(value) && !value.contains("\n")) {
                String old = prefs.getString("custom", "");
                prefs.edit().putString("custom", old.isEmpty() ? value : old + "\n" + value).apply();
            }
            render();
        }));
        add.addView(plus);
        card.addView(add);
    }

    private String habitSubtitle(String habit) {
        if (habit.equals("Drink water"))
            return "A glass at a time";
        if (habit.equals("Study"))
            return "Make a little progress";
        if (habit.equals("Move your body"))
            return "Show up for yourself";
        if (habit.equals("Read"))
            return "A few pages count";
        return "Keep the routine going";
    }

    private void divider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(0xff30363c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
        lp.topMargin = dp(5);
        lp.bottomMargin = dp(5);
        parent.addView(line, lp);
    }

    private ArrayList<String> habitList() {
        ArrayList<String> all = new ArrayList<>(Arrays.asList(defaultHabits));
        String custom = prefs.getString("custom", "");
        if (!custom.isEmpty())
            all.addAll(Arrays.asList(custom.split("\n")));
        return all;
    }

    private int completed(LocalDate day) {
        int count = 0;
        for (String habit : habitList())
            if (prefs.getBoolean(key(day, "habit:" + habit), false))
                count++;
        return count;
    }

    private int streakCount() {
        int streak = 0;
        LocalDate day = LocalDate.now();
        if (completed(day) == 0)
            day = day.minusDays(1);
        while (completed(day) > 0 && streak < 365) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }

    private void metricCard(String title, String name, String unit, String icon, int step) {
        LinearLayout card = card();
        LinearLayout header = horizontal();
        TextView label = bold(icon + "   " + title, 18, WHITE);
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        int current = value(selectedDate, name);
        int goal = name.equals("water") ? prefs.getInt("goal:waterGoal", 2000)
                : (name.equals("study") ? prefs.getInt("goal:studyGoal", 60) : 0);
        String goalText = goal > 0
                ? formatNumber(current) + " / " + formatNumber(goal) + " " + unit
                : formatNumber(current) + " " + unit;
        header.addView(bold(goalText, 13, MUTED));
        card.addView(header);
        if (goal > 0) {
            android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null,
                    android.R.attr.progressBarStyleHorizontal);
            bar.setMax(goal);
            bar.setProgress(Math.min(current, goal));
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(LIME));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(SURFACE_2));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(6));
            bp.topMargin = dp(8);
            card.addView(bar, bp);
        }
        LinearLayout actions = horizontal();
        actions.setPadding(0, dp(12), 0, 0);
        TextView minus = action("−" + step, false, () -> addValue(name, -step));
        TextView plus = action("+" + step, true, () -> addValue(name, step));
        TextView set = action("Set total", false,
                () -> entry("Set " + title.toLowerCase(Locale.US) + " total", "Whole number in " + unit, value -> {
                    try {
                        putValue(selectedDate, name, Integer.parseInt(value));
                        render();
                    } catch (Exception ignored) {
                        Toast.makeText(this, "Enter a whole number", Toast.LENGTH_SHORT).show();
                    }
                }));
        actions.addView(minus, new LinearLayout.LayoutParams(0, dp(42), 1));
        LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(0, dp(42), 1);
        plusLp.leftMargin = dp(8);
        actions.addView(plus, plusLp);
        LinearLayout.LayoutParams setLp = new LinearLayout.LayoutParams(0, dp(42), 1);
        setLp.leftMargin = dp(8);
        actions.addView(set, setLp);
        card.addView(actions);
    }

    private TextView action(String label, boolean primary, Runnable run) {
        TextView button = bold(label, 13, primary ? BG : WHITE);
        button.setGravity(Gravity.CENTER);
        button.setBackground(shape(primary ? LIME : SURFACE_2, 14));
        button.setOnClickListener(v -> tapAnim(v, run));
        return button;
    }

    private void logCard(String title, String hint) {
        LinearLayout card = card();
        LinearLayout header = horizontal();
        String icon = title.equals("Medication") ? "💊  " : "✎  ";
        header.addView(bold(icon + title, 17, WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        String k = key(selectedDate, "log:" + title);
        String old = prefs.getString(k, "");
        if (!old.isEmpty()) {
            header.addView(text("Tap to read", 11, LIME));
        }
        card.addView(header);
        String previewText = hint;
        if (!old.isEmpty()) {
            String[] lines = old.split("\n");
            int start = Math.max(0, lines.length - 3);
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < lines.length; i++) {
                if (i > start)
                    sb.append("\n");
                sb.append(lines[i]);
            }
            previewText = sb.toString();
        }
        TextView preview = text(previewText, 12, MUTED);
        preview.setMaxLines(3);
        preview.setPadding(0, dp(6), 0, dp(8));
        if (!old.isEmpty()) {
            preview.setOnClickListener(v -> {
                ScrollView sv = new ScrollView(this);
                TextView full = text(old, 13, WHITE);
                full.setPadding(dp(18), dp(14), dp(18), dp(14));
                sv.addView(full);
                new AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                        .setTitle(title)
                        .setView(sv)
                        .setPositiveButton("Close", null)
                        .show();
            });
        }
        card.addView(preview);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(-1, dp(42));
        btnLp.topMargin = dp(4);
        card.addView(action("＋  Add entry", true, () -> entry(title, hint, value -> {
            String previous = prefs.getString(k, "");
            prefs.edit().putString(k, previous.isEmpty() ? value : previous + "\n" + value).apply();
            render();
        })), btnLp);
    }

    private interface SaveText {
        void save(String value);
    }

    private void entry(String title, String hint, SaveText save) {
        EditText input = new EditText(this);
        input.setSingleLine(false);
        input.setTextColor(WHITE);
        input.setHintTextColor(MUTED);
        if (hint != null)
            input.setHint(hint);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackground(shape(SURFACE_2, 14));
        if (title.startsWith("Set "))
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(title).setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty() && save != null)
                        save.save(value);
                }).show();
    }

    private void chooseRange() {
        new AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Activity range")
                .setItems(new String[] { "Daily", "Weekly", "Monthly" }, (dialog, which) -> {
                    Toast.makeText(this, new String[] { "Daily view", "Weekly view", "Monthly view" }[which],
                            Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void calendarScreen() {
        YearMonth month = YearMonth.from(selectedDate);
        LinearLayout header = horizontal();
        TextView title = bold("Your calendar", 23, WHITE);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(header);
        LinearLayout monthRow = horizontal();
        monthRow.setPadding(0, dp(13), 0, dp(14));
        TextView previous = action("‹", false, () -> {
            selectedDate = selectedDate.minusMonths(1);
            render();
        });
        monthRow.addView(previous, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView monthName = bold(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)), 17, WHITE);
        monthName.setGravity(Gravity.CENTER);
        monthRow.addView(monthName, new LinearLayout.LayoutParams(0, -2, 1));
        monthRow.addView(action("›", false, () -> {
            selectedDate = selectedDate.plusMonths(1);
            render();
        }), new LinearLayout.LayoutParams(dp(42), dp(42)));
        content.addView(monthRow);
        LinearLayout calendar = card();
        LinearLayout week = horizontal();
        String[] weekdays = { "M", "T", "W", "T", "F", "S", "S" };
        for (String day : weekdays) {
            TextView cell = bold(day, 12, MUTED);
            cell.setGravity(Gravity.CENTER);
            week.addView(cell, new LinearLayout.LayoutParams(0, dp(34), 1));
        }
        calendar.addView(week);
        int offset = month.atDay(1).getDayOfWeek().getValue() - 1;
        int cells = ((offset + month.lengthOfMonth() + 6) / 7) * 7;
        LinearLayout row = null;
        for (int i = 0; i < cells; i++) {
            if (i % 7 == 0) {
                row = horizontal();
                calendar.addView(row);
            }
            int dayNumber = i - offset + 1;
            if (dayNumber < 1 || dayNumber > month.lengthOfMonth()) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(48), 1));
                continue;
            }
            LocalDate day = month.atDay(dayNumber);
            boolean selected = day.equals(selectedDate);
            LinearLayout box = vertical();
            box.setGravity(Gravity.CENTER);
            TextView num = bold(dayNumber + "", 13, selected ? BG : WHITE);
            num.setGravity(Gravity.CENTER);
            box.addView(num);
            if (completed(day) > 0) {
                View dot = new View(this);
                dot.setBackground(shape(selected ? BG : LIME, 4));
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(5), dp(5));
                dotLp.topMargin = dp(3);
                box.addView(dot, dotLp);
            }
            if (selected)
                box.setBackground(shape(LIME, 18));
            box.setOnClickListener(v -> {
                selectedDate = day;
                render();
            });
            row.addView(box, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        LinearLayout selected = card();
        selected.addView(bold(selectedDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US)), 18, WHITE));
        selected.addView(text("Keep showing up for yourself.", 12, MUTED));
        LinearLayout summary = horizontal();
        summary.setPadding(0, dp(14), 0, dp(5));
        summary.addView(stat(completed(selectedDate) + "/" + habitList().size(), "habits done"),
                new LinearLayout.LayoutParams(0, -2, 1));
        summary.addView(stat(formatNumber(value(selectedDate, "steps")), "steps"),
                new LinearLayout.LayoutParams(0, -2, 1));
        summary.addView(stat(formatNumber(value(selectedDate, "study")), "study min"),
                new LinearLayout.LayoutParams(0, -2, 1));
        selected.addView(summary);
        section("Habits for this day", "Add", () -> entry("New daily habit", null, value -> {
            String old = prefs.getString("custom", "");
            if (!habitList().contains(value))
                prefs.edit().putString("custom", old.isEmpty() ? value : old + "\n" + value).apply();
            render();
        }));
        habitCard();
        section("Scheduled / Medications", "Add", () -> addRecurringDialog());
        recurringCard();
    }

    private void recurringCard() {
        LinearLayout card = card();
        String raw = prefs.getString("recurring:list", "");
        if (raw.isEmpty()) {
            card.addView(
                    text("Nothing scheduled. Tap Add to set a recurring item (e.g. B12 every 2 days).", 12, MUTED));
            return;
        }
        String[] items = raw.split("\n");
        int shown = 0;
        for (String item : items) {
            String[] parts = item.split("\\|");
            if (parts.length != 3)
                continue;
            String name = parts[0];
            LocalDate start;
            int interval;
            try {
                start = LocalDate.parse(parts[1]);
                interval = Math.max(1, Integer.parseInt(parts[2]));
            } catch (Exception e) {
                continue;
            }
            long diff = java.time.temporal.ChronoUnit.DAYS.between(start, selectedDate);
            if (diff < 0 || diff % interval != 0)
                continue;
            shown++;
            boolean done = prefs.getBoolean(key(selectedDate, "rec:" + name), false);
            LinearLayout row = horizontal();
            row.setPadding(0, dp(8), 0, dp(8));
            TextView check = bold(done ? "✓" : "○", 16, done ? LIME : MUTED);
            check.setPadding(0, 0, dp(12), 0);
            row.addView(check);
            LinearLayout copy = vertical();
            copy.addView(bold(name, 14, done ? MUTED : WHITE));
            copy.addView(text("Every " + interval + (interval == 1 ? " day" : " days"), 11, DIM));
            row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            TextView del = bold("✕", 13, DIM);
            del.setPadding(dp(12), dp(4), dp(4), dp(4));
            del.setOnClickListener(v -> {
                StringBuilder sb = new StringBuilder();
                for (String it : items) {
                    if (!it.equals(item)) {
                        if (sb.length() > 0)
                            sb.append("\n");
                        sb.append(it);
                    }
                }
                prefs.edit().putString("recurring:list", sb.toString()).apply();
                render();
            });
            row.addView(del);
            row.setOnClickListener(v -> {
                prefs.edit().putBoolean(key(selectedDate, "rec:" + name), !done).apply();
                render();
            });
            card.addView(row);
        }
        if (shown == 0) {
            card.addView(text("Nothing scheduled for this day.", 12, MUTED));
        }
    }

    private void addRecurringDialog() {
        LinearLayout box = vertical();
        box.setPadding(dp(18), dp(10), dp(18), dp(4));
        EditText nameInput = new EditText(this);
        nameInput.setHint("Item name");
        nameInput.setTextColor(WHITE);
        nameInput.setHintTextColor(MUTED);
        nameInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        nameInput.setBackground(shape(SURFACE_2, 14));
        box.addView(nameInput);
        EditText intervalInput = new EditText(this);
        intervalInput.setHint("Repeat every N days (e.g. 2)");
        intervalInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        intervalInput.setTextColor(WHITE);
        intervalInput.setHintTextColor(MUTED);
        intervalInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        intervalInput.setBackground(shape(SURFACE_2, 14));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.topMargin = dp(10);
        box.addView(intervalInput, ip);
        new AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Add recurring item")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String name = nameInput.getText().toString().trim().replace("|", " ").replace("\n", " ");
                    String intStr = intervalInput.getText().toString().trim();
                    if (name.isEmpty() || intStr.isEmpty())
                        return;
                    try {
                        int interval = Math.max(1, Integer.parseInt(intStr));
                        String entry = name + "|" + selectedDate.toString() + "|" + interval;
                        String old = prefs.getString("recurring:list", "");
                        prefs.edit().putString("recurring:list", old.isEmpty() ? entry : old + "\n" + entry).apply();
                        render();
                    } catch (Exception ignored) {
                        Toast.makeText(this, "Enter a valid number of days", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void workoutScreen() {
        LinearLayout title = horizontal();
        LinearLayout copy = vertical();
        copy.addView(text("ACTIVITY", 11, LIME));
        copy.addView(bold("Workout session", 24, WHITE));
        title.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        TextView session = pill(workoutRunning ? "PAUSE" : "START", workoutRunning, () -> toggleWorkout());
        title.addView(session);
        if (workoutAccumMs > 0 || workoutRunning) {
            TextView finish = pill("FINISH", false, () -> finishWorkout());
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-2, -2);
            fp.leftMargin = dp(8);
            title.addView(finish, fp);
        }
        content.addView(title);

        LinearLayout timer = card();
        timer.setGravity(Gravity.CENTER);
        timerLabel = bold(workoutTime(), 34, LIME);
        timerLabel.setGravity(Gravity.CENTER);
        timer.addView(timerLabel);
        TextView caption = text(workoutRunning ? "SESSION IN PROGRESS" : "READY WHEN YOU ARE", 10, MUTED);
        caption.setPadding(0, dp(6), 0, dp(12));
        timer.addView(caption);
        LinearLayout exerciseRow = horizontal();
        exerciseRow.addView(action("‹", false, () -> cycleExercise(-1)), new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView name = bold(exercise.toUpperCase(Locale.US), 20, WHITE);
        name.setGravity(Gravity.CENTER);
        exerciseRow.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        exerciseRow.addView(action("›", false, () -> cycleExercise(1)), new LinearLayout.LayoutParams(dp(42), dp(42)));
        timer.addView(exerciseRow);
        timer.addView(text(
                "SET " + (value(selectedDate, "sets") + 1) + "  /  " + Math.max(4, value(selectedDate, "sets") + 1), 11,
                MUTED));

        section("Current set", null, null);
        LinearLayout controls = card();
        LinearLayout row = horizontal();
        row.addView(controlGroup("REPS", reps, 1, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView at = bold("×", 20, DIM);
        at.setGravity(Gravity.CENTER);
        row.addView(at, new LinearLayout.LayoutParams(dp(28), -2));
        row.addView(controlGroup("KG", weight, 2, false), new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(row);
        LinearLayout drop = horizontal();
        drop.setGravity(Gravity.CENTER);
        TextView dropSet = action("＋  ADD DROP SET" + (dropSets > 0 ? "  (" + dropSets + ")" : ""), false, () -> {
            dropSets++;
            render();
        });
        LinearLayout.LayoutParams dropLp = new LinearLayout.LayoutParams(-2, dp(40));
        dropLp.topMargin = dp(14);
        drop.addView(dropSet, dropLp);
        controls.addView(drop);
        TextView log = action("LOG SET", true, () -> logWorkoutSet());
        LinearLayout.LayoutParams logLp = new LinearLayout.LayoutParams(-1, dp(52));
        logLp.topMargin = dp(15);
        controls.addView(log, logLp);

        section("Session notes", null, null);
        logCard("Workout details", "Exercise / sets / reps / weight");
        LinearLayout history = card();
        history.addView(bold("Today’s activity", 17, WHITE));
        history.addView(text(value(selectedDate, "sets") + " sets  ·  " + formatNumber(value(selectedDate, "volume"))
                + " kg total volume", 12, MUTED));
    }

    private long workoutElapsedMs() {
        return workoutAccumMs + (workoutRunning ? Math.max(0, System.currentTimeMillis() - workoutStartedAt) : 0L);
    }

    private String workoutTime() {
        long elapsed = Math.max(0, workoutElapsedMs() / 1000L);
        return String.format(Locale.US, "%02d:%02d", elapsed / 60, elapsed % 60);
    }

    private void toggleWorkout() {
        if (workoutRunning) {
            workoutAccumMs += Math.max(0, System.currentTimeMillis() - workoutStartedAt);
            workoutRunning = false;
            prefs.edit()
                    .putBoolean("workout:running", false)
                    .putLong("workout:accumMs", workoutAccumMs)
                    .apply();
        } else {
            workoutStartedAt = System.currentTimeMillis();
            workoutRunning = true;
            android.content.SharedPreferences.Editor ed = prefs.edit()
                    .putBoolean("workout:running", true)
                    .putLong("workout:startedAt", workoutStartedAt)
                    .putLong("workout:accumMs", workoutAccumMs);
            if (!prefs.contains("workout:date")) {
                ed.putString("workout:date", LocalDate.now().toString());
            }
            ed.apply();
        }
        render();
    }

    private void finishWorkout() {
        long elapsedMs = workoutElapsedMs();
        long elapsedMinutes = Math.max(1, elapsedMs / 60000L);
        String dateStr = prefs.getString("workout:date", LocalDate.now().toString());
        LocalDate storedDate = LocalDate.parse(dateStr);
        putValue(storedDate, "workout", value(storedDate, "workout") + (int) elapsedMinutes);
        workoutRunning = false;
        workoutStartedAt = 0L;
        workoutAccumMs = 0L;
        prefs.edit()
                .remove("workout:running")
                .remove("workout:startedAt")
                .remove("workout:accumMs")
                .remove("workout:date")
                .apply();
        render();
    }

    private void cycleExercise(int direction) {
        String[] exercises = { "Barbell squat", "Bench press", "Deadlift", "Overhead press", "Lat pulldown" };
        int current = 0;
        for (int i = 0; i < exercises.length; i++)
            if (exercises[i].equals(exercise))
                current = i;
        exercise = exercises[(current + direction + exercises.length) % exercises.length];
        render();
    }

    private LinearLayout controlGroup(String label, int initial, int type, boolean isReps) {
        LinearLayout group = vertical();
        group.setGravity(Gravity.CENTER);
        TextView labelView = bold(label, 10, MUTED);
        labelView.setGravity(Gravity.CENTER);
        group.addView(labelView);
        LinearLayout adjust = horizontal();
        adjust.setGravity(Gravity.CENTER);
        TextView minus = controlKey("−", () -> {
            if (isReps)
                reps = Math.max(1, reps - 1);
            else
                weight = Math.max(0, weight - 2);
            render();
        });
        adjust.addView(minus, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView number = bold(initial + "", 22, WHITE);
        number.setGravity(Gravity.CENTER);
        adjust.addView(number, new LinearLayout.LayoutParams(0, dp(44), 1));
        TextView plus = controlKey("+", () -> {
            if (isReps)
                reps = Math.min(100, reps + 1);
            else
                weight = Math.min(1000, weight + 2);
            render();
        });
        adjust.addView(plus, new LinearLayout.LayoutParams(dp(38), dp(38)));
        group.addView(adjust);
        TextView unit = text(isReps ? "reps" : "kg", 10, MUTED);
        unit.setGravity(Gravity.CENTER);
        group.addView(unit);
        return group;
    }

    private TextView controlKey(String symbol, Runnable action) {
        TextView view = bold(symbol, 21, BG);
        view.setGravity(Gravity.CENTER);
        view.setBackground(shape(LIME, 12));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private void logWorkoutSet() {
        putValue(selectedDate, "sets", value(selectedDate, "sets") + 1);
        putValue(selectedDate, "volume", value(selectedDate, "volume") + reps * weight);
        String logKey = key(selectedDate, "log:Workout details");
        String old = prefs.getString(logKey, "");
        String item = exercise + " · " + reps + " reps × " + weight + " kg"
                + (dropSets > 0 ? " · " + dropSets + " drop sets" : "");
        prefs.edit().putString(logKey, old.isEmpty() ? item : old + "\n" + item).apply();
        dropSets = 0;
        Toast.makeText(this, "Set logged", Toast.LENGTH_SHORT).show();
        render();
    }

    private void insightsScreen() {
        YearMonth month = YearMonth.from(selectedDate);
        LinearLayout header = horizontal();
        LinearLayout heading = vertical();
        heading.addView(text("YOUR PROGRESS", 11, LIME));
        heading.addView(bold("Insights", 24, WHITE));
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(action("‹", false, () -> {
            selectedDate = selectedDate.minusMonths(1);
            render();
        }), new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView monthName = bold(month.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)), 13, WHITE);
        monthName.setGravity(Gravity.CENTER);
        header.addView(monthName, new LinearLayout.LayoutParams(dp(74), -2));
        header.addView(action("›", false, () -> {
            selectedDate = selectedDate.plusMonths(1);
            render();
        }), new LinearLayout.LayoutParams(dp(42), dp(42)));
        content.addView(header);

        LinearLayout metrics = vertical();
        metrics.setPadding(0, dp(15), 0, dp(1));
        LinearLayout first = horizontal();
        first.addView(insightTile("◷", "Training time", minutesAsHours(monthTotal(month, "workout"))),
                new LinearLayout.LayoutParams(0, dp(104), 1));
        View gap = new View(this);
        first.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
        first.addView(insightTile("✣", "Total volume", formatNumber(monthTotal(month, "volume")) + " kg"),
                new LinearLayout.LayoutParams(0, dp(104), 1));
        metrics.addView(first);
        LinearLayout second = horizontal();
        second.setPadding(0, dp(10), 0, 0);
        second.addView(insightTile("▦", "Workouts", monthWorkoutCount(month) + ""),
                new LinearLayout.LayoutParams(0, dp(104), 1));
        second.addView(new View(this), new LinearLayout.LayoutParams(dp(10), 1));
        second.addView(insightTile("⌁", "Total sets", formatNumber(monthTotal(month, "sets"))),
                new LinearLayout.LayoutParams(0, dp(104), 1));
        metrics.addView(second);
        content.addView(metrics);

        LinearLayout volume = card();
        LinearLayout volumeHeader = horizontal();
        volumeHeader.addView(bold("Monthly volume", 18, WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        volumeHeader.addView(text("Last 4 weeks", 11, MUTED));
        volume.addView(volumeHeader);
        VolumeChart chart = new VolumeChart(this, month);
        LinearLayout.LayoutParams chartLp = new LinearLayout.LayoutParams(-1, dp(190));
        chartLp.topMargin = dp(6);
        volume.addView(chart, chartLp);
        section("Activity totals", null, null);
        activityTile("Steps", monthTotal(month, "steps"), "steps");
        activityTile("Water", monthTotal(month, "water"), "ml");
        activityTile("Study", monthTotal(month, "study"), "min");
        activityTile("Habits completed", monthTotal(month, "habits"), "habits");

        section("Recent workouts", null, null);
        for (int i = 0; i < 5; i++) {
            LocalDate day = LocalDate.now().minusDays(i);
            String log = prefs.getString(key(day, "log:Workout details"), "");
            if (!log.isEmpty()) {
                LinearLayout recent = card();
                recent.addView(text(day.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)), 11, MUTED));
                recent.addView(bold(log.split("\n")[0], 15, WHITE));
                recent.addView(text(formatNumber(value(day, "volume")) + " kg  ·  " + value(day, "workout") + " min",
                        11, MUTED));
            }
        }
    }

    private View insightTile(String icon, String label, String amount) {
        LinearLayout tile = vertical();
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(14), dp(12), dp(12), dp(12));
        tile.setBackground(shape(SURFACE_2, 20));
        tile.addView(bold(icon + "   " + label, 12, MUTED));
        TextView value = bold(amount, 21, WHITE);
        value.setPadding(0, dp(8), 0, 0);
        tile.addView(value);
        return tile;
    }

    private String minutesAsHours(int minutes) {
        return String.format(Locale.US, "%.1f hrs", minutes / 60.0);
    }

    private int monthTotal(YearMonth month, String name) {
        int total = 0;
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            LocalDate d = month.atDay(day);
            total += name.equals("habits") ? completed(d) : value(d, name);
        }
        return total;
    }

    private int monthWorkoutCount(YearMonth month) {
        int count = 0;
        for (int day = 1; day <= month.lengthOfMonth(); day++)
            if (value(month.atDay(day), "sets") > 0)
                count++;
        return count;
    }

    private void activityTile(String title, int total, String unit) {
        LinearLayout card = card();
        LinearLayout line = horizontal();
        line.addView(bold(title, 15, WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        line.addView(bold(formatNumber(total) + " " + unit, 13, LIME));
        card.addView(line);
    }

    private void settingsScreen() {
        content.addView(text("PERSONALIZE", 11, LIME));
        content.addView(bold("Settings", 24, WHITE));
        content.addView(text("Make your daily plan feel like yours.", 12, MUTED));
        section("Goals", null, null);
        goalCard("Daily steps", "steps", 8000, "steps / day", "⌁", LIME);
        goalCard("Water intake", "waterGoal", 2000, "ml / day", "💧", 0xff4da6ff);
        goalCard("Focus time", "studyGoal", 60, "min / day", "📖", 0xffa78bfa);
        section("Your habits", "＋ Add", () -> entry("New daily habit", null, value -> {
            String old = prefs.getString("custom", "");
            if (!habitList().contains(value))
                prefs.edit().putString("custom", old.isEmpty() ? value : old + "\n" + value).apply();
            render();
        }));
        LinearLayout habits = card();
        for (String habit : habitList()) {
            LinearLayout row = horizontal();
            row.addView(bold(habit, 15, WHITE), new LinearLayout.LayoutParams(0, dp(42), 1));
            row.addView(text("Daily  ·  ›", 12, MUTED));
            habits.addView(row);
            divider(habits);
        }
        LinearLayout privacy = card();
        privacy.addView(bold("Private by design", 16, WHITE));
        privacy.addView(
                text("Your daily data is stored on this device. There is no account or cloud sync.", 12, MUTED));
    }

    private void goalCard(String title, String name, int fallback, String unit, String icon, int accent) {
        LinearLayout card = card();
        LinearLayout top = horizontal();
        TextView badge = bold(icon, 16, accent);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(shape(SURFACE_2, 12));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(38), dp(38));
        bp.rightMargin = dp(12);
        top.addView(badge, bp);
        LinearLayout copy = vertical();
        copy.addView(bold(title, 15, WHITE));
        copy.addView(text("Daily target", 11, MUTED));
        top.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(bold("✎", 15, MUTED));
        card.addView(top);
        LinearLayout bottom = horizontal();
        bottom.setPadding(0, dp(12), 0, 0);
        bottom.addView(bold(formatNumber(prefs.getInt("goal:" + name, fallback)), 22, accent));
        bottom.addView(text("  " + unit, 12, MUTED));
        card.addView(bottom);
        card.setOnClickListener(
                v -> tapAnim(v, () -> entry("Set " + title.toLowerCase(Locale.US), "Whole number", value -> {
                    try {
                        prefs.edit().putInt("goal:" + name, Math.max(1, Integer.parseInt(value))).apply();
                        render();
                    } catch (Exception ignored) {
                        Toast.makeText(this, "Enter a whole number", Toast.LENGTH_SHORT).show();
                    }
                })));
    }

    private int stepGoal() {
        return prefs.getInt("goal:steps", 8000);
    }

    private class ProgressRing extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float progress;
        private final int done;
        private final int total;

        ProgressRing(Activity context, int done, int total) {
            super(context);
            this.done = done;
            this.total = Math.max(1, total);
            this.progress = Math.max(0f, Math.min(1f, done / (float) this.total));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float radius = Math.min(cx, cy) - dp(10);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(11));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xff464c4a);
            canvas.drawCircle(cx, cy, radius, paint);
            if (progress > 0) {
                paint.setColor(LIME);
                canvas.drawArc(new RectF(cx - radius, cy - radius, cx + radius, cy + radius), -90, 360 * progress,
                        false, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(WHITE);
            paint.setTextSize(dp(27));
            canvas.drawText(Math.round(progress * 100) + "%", cx, cy + dp(2), paint);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            paint.setTextSize(dp(10));
            paint.setColor(MUTED);
            canvas.drawText("COMPLETED", cx, cy + dp(19), paint);
        }
    }

    private class StepChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        StepChart(Activity context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float pad = dp(5), base = h - dp(19), chartH = h - dp(35), gap = dp(12);
            float barW = (w - pad * 2 - gap * 6) / 7f;
            int max = 1;
            for (int i = 6; i >= 0; i--)
                max = Math.max(max, value(selectedDate.minusDays(i), "steps"));
            paint.setColor(0xff363c3d);
            paint.setStrokeWidth(dp(1));
            canvas.drawLine(pad, base, w - pad, base, paint);
            for (int i = 0; i < 7; i++) {
                LocalDate d = selectedDate.minusDays(6 - i);
                float amount = value(d, "steps") / (float) max;
                float barH = Math.max(dp(6), chartH * amount);
                float left = pad + i * (barW + gap);
                RectF rect = new RectF(left, base - barH, left + barW, base);
                paint.setColor(d.equals(selectedDate) ? LIME : 0xffd7f99b);
                canvas.drawRoundRect(rect, dp(7), dp(7), paint);
                paint.setColor(MUTED);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(dp(9));
                paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                canvas.drawText(d.format(DateTimeFormatter.ofPattern("EE", Locale.US)).substring(0, 1), left + barW / 2,
                        h - dp(4), paint);
            }
        }
    }

    private class VolumeChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final YearMonth month;

        VolumeChart(Activity context, YearMonth month) {
            super(context);
            this.month = month;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth(), height = getHeight();
            float left = dp(8), right = width - dp(8), top = dp(20), bottom = height - dp(24);
            int weeks = 4;
            float[] vals = new float[weeks];
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                int week = Math.min(weeks - 1, (day - 1) / 7);
                vals[week] += value(month.atDay(day), "volume");
            }
            float max = 1;
            for (float value : vals)
                max = Math.max(max, value);
            float stepX = (right - left) / (weeks - 1);
            float chartH = bottom - top;
            Path line = new Path();
            Path fill = new Path();
            for (int i = 0; i < weeks; i++) {
                float x = left + i * stepX;
                float y = bottom - (vals[i] / max) * chartH * 0.86f - dp(4);
                if (i == 0) {
                    line.moveTo(x, y);
                    fill.moveTo(x, bottom);
                    fill.lineTo(x, y);
                } else {
                    float px = left + (i - 1) * stepX;
                    float py = bottom - (vals[i - 1] / max) * chartH * 0.86f - dp(4);
                    float mid = (px + x) / 2;
                    line.cubicTo(mid, py, mid, y, x, y);
                    fill.cubicTo(mid, py, mid, y, x, y);
                }
                if (i == weeks - 1)
                    fill.lineTo(x, bottom);
            }
            fill.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new android.graphics.LinearGradient(0, top, 0, bottom, 0x663f6c1f, 0x003f6c1f,
                    android.graphics.Shader.TileMode.CLAMP));
            canvas.drawPath(fill, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(LIME);
            canvas.drawPath(line, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(MUTED);
            paint.setTextSize(dp(9));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            String[] labels = { "Week 1", "Week 2", "Week 3", "Week 4" };
            for (int i = 0; i < weeks; i++)
                canvas.drawText(labels[i], left + i * stepX, height - dp(4), paint);
        }
    }
}
