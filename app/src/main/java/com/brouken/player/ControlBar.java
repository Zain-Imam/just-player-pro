package com.brouken.player;

import android.content.Context;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;

final class ControlBar {

    private ControlBar() {
    }

    static void attach(final View playerView, final Runnable onInteraction) {
        final HorizontalScrollView strip = playerView.findViewById(R.id.controls_scroll_view);
        final ImageButton toggle = playerView.findViewById(R.id.control_bar_toggle);
        final Context context = playerView.getContext();
        final ControlOrder.BarMode mode = ControlOrder.barMode(context);

        strip.setOnScrollChangeListener((view, x, y, oldX, oldY) -> onInteraction.run());
        if (mode == ControlOrder.BarMode.ALWAYS_OPEN) {
            toggle.setVisibility(View.GONE);
            return;
        }

        show(strip, toggle, mode == ControlOrder.BarMode.START_COLLAPSED
                || ControlOrder.barCollapsed(context));
        toggle.setOnClickListener(view -> {
            final boolean collapsed = strip.getVisibility() == View.VISIBLE;
            show(strip, toggle, collapsed);
            if (mode == ControlOrder.BarMode.REMEMBER) {
                ControlOrder.setBarCollapsed(context, collapsed);
            }
            onInteraction.run();
        });
    }

    private static void show(final HorizontalScrollView strip, final ImageButton toggle,
                             final boolean collapsed) {
        // Keep the strip measured so closing it does not move the clock or toggle.
        strip.setVisibility(collapsed ? View.INVISIBLE : View.VISIBLE);
        toggle.setImageResource(collapsed ? R.drawable.ic_keyboard_arrow_left_24dp
                : R.drawable.ic_keyboard_arrow_right_24dp);
        toggle.setContentDescription(toggle.getContext().getString(collapsed
                ? R.string.controls_bar_show : R.string.controls_bar_hide));
    }
}
