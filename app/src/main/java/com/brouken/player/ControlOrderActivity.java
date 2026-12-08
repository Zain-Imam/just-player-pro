package com.brouken.player;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// top of the list is the leftmost button; arrows instead of drag for the D-pad
public class ControlOrderActivity extends AppCompatActivity {

    private final List<String> order = new ArrayList<>();
    private final Set<String> hidden = new LinkedHashSet<>();

    private LinearLayout rows;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        Accent.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_control_order);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(R.string.pref_controls_order);
        }

        rows = findViewById(R.id.control_order_rows);

        order.addAll(ControlOrder.order(this));
        hidden.addAll(ControlOrder.hidden(this));

        final TextView barMode = findViewById(R.id.control_bar_mode_value);
        barMode.setText(ControlOrder.barMode(this).label);
        findViewById(R.id.control_bar_mode_row).setOnClickListener(v -> {
            final ControlOrder.BarMode[] modes = ControlOrder.BarMode.values();
            final CharSequence[] labels = new CharSequence[modes.length];
            for (int i = 0; i < modes.length; i++) {
                labels[i] = getText(modes[i].label);
            }
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(R.string.controls_bar_mode)
                    .setSingleChoiceItems(labels, ControlOrder.barMode(this).ordinal(), (dialog, which) -> {
                        ControlOrder.setBarMode(this, modes[which]);
                        barMode.setText(modes[which].label);
                        dialog.dismiss();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });

        final Button reset = findViewById(R.id.control_order_reset);
        reset.setOnClickListener(v -> {
            ControlOrder.reset(this);
            order.clear();
            order.addAll(ControlOrder.order(this));
            hidden.clear();
            barMode.setText(ControlOrder.barMode(this).label);
            draw(0);
        });

        draw(-1);
    }

    // rebuilding drops the focused view, so focus is restored afterwards
    private void draw(final int focusRow) {
        draw(focusRow, true);
    }

    private void draw(final int focusRow, final boolean focusUp) {
        rows.removeAllViews();
        final LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < order.size(); i++) {
            final String key = order.get(i);
            final View row = inflater.inflate(R.layout.item_control_order, rows, false);
            final TextView name = row.findViewById(R.id.row_name);
            final TextView note = row.findViewById(R.id.row_note);
            final ImageButton up = row.findViewById(R.id.row_up);
            final ImageButton down = row.findViewById(R.id.row_down);
            final CheckBox shown = row.findViewById(R.id.row_shown);

            name.setText(ControlOrder.label(key));
            final android.widget.ImageView icon = row.findViewById(R.id.row_icon);
            icon.setImageResource(ControlOrder.icon(key));

            final Integer why = ControlOrder.unavailableReason(this, key);
            if (why != null) {
                note.setText(why);
                note.setVisibility(View.VISIBLE);
                name.setAlpha(0.5f);
                note.setAlpha(0.5f);
                icon.setAlpha(0.5f);
            } else if (ControlOrder.QUALITY.equals(key)) {
                note.setText(R.string.controls_quality_note);
                note.setVisibility(View.VISIBLE);
            } else if (ControlOrder.QUEUE.equals(key)) {
                note.setText(R.string.controls_queue_note);
                note.setVisibility(View.VISIBLE);
            }

            final int index = i;
            up.setEnabled(i > 0);
            up.setAlpha(i > 0 ? 1f : 0.3f);
            up.setOnClickListener(v -> move(index, index - 1));

            down.setEnabled(i < order.size() - 1);
            down.setAlpha(i < order.size() - 1 ? 1f : 0.3f);
            down.setOnClickListener(v -> move(index, index + 1));

            shown.setChecked(!hidden.contains(key));
            if (!ControlOrder.canHide(key)) {
                shown.setEnabled(false);
                shown.setAlpha(0.3f);
            } else if (why != null) {
                shown.setEnabled(false);
                shown.setAlpha(0.3f);
            } else {
                shown.setOnCheckedChangeListener((view, checked) -> {
                    if (checked) {
                        hidden.remove(key);
                    } else {
                        hidden.add(key);
                    }
                    save();
                });
            }

            rows.addView(row);
        }

        // focus stays on the arrow just used, so repeated presses keep moving the button
        if (focusRow >= 0 && focusRow < rows.getChildCount()) {
            final View row = rows.getChildAt(focusRow);
            final View wanted = row.findViewById(focusUp ? R.id.row_up : R.id.row_down);
            final View other = row.findViewById(focusUp ? R.id.row_down : R.id.row_up);
            final View target = wanted.isEnabled() ? wanted : other;
            target.post(target::requestFocus);
        }
    }

    private void move(final int from, final int to) {
        if (to < 0 || to >= order.size()) {
            return;
        }
        final String key = order.remove(from);
        order.add(to, key);
        save();
        draw(to, to < from);
    }

    private void save() {
        ControlOrder.save(this, order, hidden);
    }

    @Override
    public boolean onOptionsItemSelected(final android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
