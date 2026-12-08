package com.brouken.player.osd;

import android.content.Context;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.media3.common.util.Util;
import androidx.recyclerview.widget.RecyclerView;

import com.brouken.player.R;
import com.brouken.player.osd.item.LeftOrRightOsdSettingsItem;
import com.brouken.player.osd.item.OsdSettingsItem;
import com.brouken.player.osd.item.SimpleOsdSettingsItem;

public class OsdSettingsAdapter extends RecyclerView.Adapter<OsdSettingsAdapter.OsdSettingsViewHolder> {

    protected final Context context;
    private final LayoutInflater layoutInflater;
    protected OsdSettingsItem[] items;

    public OsdSettingsAdapter(@NonNull Context context) {
        this.context = context;
        this.layoutInflater = LayoutInflater.from(context);
    }

    @NonNull
    @Override
    public OsdSettingsViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view;
        final com.brouken.player.PlayerStyle style = rowStyle();
        final LayoutInflater layoutInflater = rowInflater();
        switch (viewType) {
            case LeftOrRightOsdSettingsItem.VIEW_TYPE:
                view = layoutInflater.inflate(R.layout.osd_settings_item_left_or_right, parent, false);
                if (style != null) {
                    style.dressOsdRow(view);
                }
                return new ValueOsdSettingsViewHolder(view);
            case SimpleOsdSettingsItem.VIEW_TYPE:
                view = layoutInflater.inflate(R.layout.osd_settings_item_simple, parent, false);
                if (style != null) {
                    style.dressOsdRow(view);
                }
                return new SimpleOsdSettingsViewHolder(view);
            default:
                throw new IllegalArgumentException("Unknown viewType: " + viewType);
        }
    }

    // the player's own style; the look panel draws a preview instead
    @androidx.annotation.Nullable
    protected com.brouken.player.PlayerStyle rowStyle() {
        return com.brouken.player.PlayerStyle.of(context);
    }

    protected LayoutInflater rowInflater() {
        return layoutInflater;
    }

    @Override
    public void onBindViewHolder(@NonNull OsdSettingsViewHolder holder, int position) {
        OsdSettingsItem item = items[position];
        holder.bind(item);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public int getItemCount() {
        return items.length;
    }

    @Override
    public int getItemViewType(int position) {
        return items[position].getViewType();
    }

    public static abstract class OsdSettingsViewHolder extends RecyclerView.ViewHolder {

        public OsdSettingsViewHolder(@NonNull View itemView) {
            super(itemView);
        }

        abstract void bind(OsdSettingsItem item);

    }

    private class ValueOsdSettingsViewHolder extends OsdSettingsViewHolder {

        private final TextView titleTextView;
        private final TextView summaryTextView;

        private ValueOsdSettingsViewHolder(View itemView) {
            super(itemView);

            if (Util.SDK_INT < 26) {
                // workaround for https://github.com/google/ExoPlayer/issues/9061
                itemView.setFocusable(true);
            }

            titleTextView = itemView.findViewById(android.R.id.title);
            summaryTextView = itemView.findViewById(android.R.id.summary);

            View button1 = itemView.findViewById(android.R.id.button1);
            View button2 = itemView.findViewById(android.R.id.button2);

            repeatWhileHeld(button1, this::notifySettingLeftPressed);
            repeatWhileHeld(button2, this::notifySettingRightPressed);

            itemView.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    boolean isLtr = v.getLayoutDirection() != View.LAYOUT_DIRECTION_RTL;
                    switch (event.getKeyCode()) {
                        case KeyEvent.KEYCODE_DPAD_LEFT:
                            if (isLtr) {
                                button1.setPressed(true);
                                button1.setPressed(false);
                                notifySettingLeftPressed();
                            } else {
                                button2.setPressed(true);
                                button2.setPressed(false);
                                notifySettingRightPressed();
                            }
                            return true;
                        case KeyEvent.KEYCODE_DPAD_RIGHT:
                            if (isLtr) {
                                button2.setPressed(true);
                                button2.setPressed(false);
                                notifySettingRightPressed();
                            } else {
                                button1.setPressed(true);
                                button1.setPressed(false);
                                notifySettingLeftPressed();
                            }
                            return true;
                    }
                }
                return false;
            });
        }

        @Override
        void bind(OsdSettingsItem item) {
            LeftOrRightOsdSettingsItem valueItem = (LeftOrRightOsdSettingsItem) item;
            titleTextView.setText(valueItem.title);
            if (valueItem.summary == null) {
                summaryTextView.setVisibility(View.GONE);
            } else {
                summaryTextView.setText(valueItem.summary);
            }
            android.graphics.drawable.GradientDrawable dot = null;
            if (valueItem.summaryColor != null) {
                final int size = Math.round(12 * itemView.getResources().getDisplayMetrics().density);
                dot = new android.graphics.drawable.GradientDrawable();
                dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                dot.setSize(size, size);
                dot.setColor(valueItem.summaryColor);
                // white would vanish on a light panel
                dot.setStroke(Math.max(1, size / 12), 0x66808080);
                summaryTextView.setCompoundDrawablePadding(size / 2);
            }
            summaryTextView.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
        }

        private void repeatWhileHeld(final View button, final Runnable press) {
            // kept for accessibility services and a hardware Enter
            button.setOnClickListener(v -> press.run());

            // waits out the long-press timeout so a tap is still one step
            final long first = android.view.ViewConfiguration.getLongPressTimeout();
            final long gap = 60;
            final Runnable[] repeater = new Runnable[1];
            repeater[0] = () -> {
                press.run();
                button.postDelayed(repeater[0], gap);
            };

            button.setOnTouchListener((v, event) -> {
                switch (event.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        button.postDelayed(repeater[0], first);
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        button.removeCallbacks(repeater[0]);
                        break;
                    default:
                        break;
                }
                // not consumed: click, ripple and accessibility still need it
                return false;
            });
        }

        // a posted repeat can fire after the row is gone (NO_POSITION)
        private void notifySettingLeftPressed() {
            final int position = getBindingAdapterPosition();
            if (position < 0 || position >= items.length) {
                return;
            }
            LeftOrRightOsdSettingsItem item = (LeftOrRightOsdSettingsItem) items[position];
            item.listener.onSettingLeftClick(position);
        }

        private void notifySettingRightPressed() {
            final int position = getBindingAdapterPosition();
            if (position < 0 || position >= items.length) {
                return;
            }
            LeftOrRightOsdSettingsItem item = (LeftOrRightOsdSettingsItem) items[position];
            item.listener.onSettingRightClick(position);
        }

    }

    private class SimpleOsdSettingsViewHolder extends OsdSettingsViewHolder {

        private final TextView titleTextView;
        private final ImageView iconView;
        private final ImageView trailingView;

        private SimpleOsdSettingsViewHolder(View itemView) {
            super(itemView);

            if (Util.SDK_INT < 26) {
                // workaround for https://github.com/google/ExoPlayer/issues/9061
                itemView.setFocusable(true);
            }

            titleTextView = itemView.findViewById(android.R.id.title);
            iconView = itemView.findViewById(android.R.id.icon);
            trailingView = itemView.findViewById(com.brouken.player.R.id.osd_trailing_action);

            itemView.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                SimpleOsdSettingsItem item = (SimpleOsdSettingsItem) items[position];
                item.listener.onSettingClicked(position);
            });

            // named for focus search, with generated ids as recycled rows share one
            if (trailingView != null) {
                if (itemView.getId() == View.NO_ID) {
                    itemView.setId(View.generateViewId());
                }
                if (trailingView.getId() == View.NO_ID
                        || trailingView.getId() == R.id.osd_trailing_action) {
                    trailingView.setId(View.generateViewId());
                }
                itemView.setNextFocusRightId(trailingView.getId());
                trailingView.setNextFocusLeftId(itemView.getId());

                trailingView.setOnClickListener(v -> {
                    int position = getBindingAdapterPosition();
                    if (position < 0 || position >= items.length) {
                        return;
                    }
                    SimpleOsdSettingsItem item = (SimpleOsdSettingsItem) items[position];
                    if (item.trailingListener != null) {
                        item.trailingListener.onSettingClicked(position);
                    }
                });
            }
        }

        @Override
        void bind(OsdSettingsItem item) {
            SimpleOsdSettingsItem simpleItem = (SimpleOsdSettingsItem) item;
            titleTextView.setText(simpleItem.title);
            if (simpleItem.icon == null) {
                iconView.setVisibility(View.GONE);
            } else {
                iconView.setVisibility(View.VISIBLE);
                iconView.setImageDrawable(simpleItem.icon);
            }
            // rows are recycled, so hide a trailing button this row doesn't use
            if (trailingView != null) {
                if (simpleItem.trailingIcon == null || simpleItem.trailingListener == null) {
                    trailingView.setVisibility(View.GONE);
                    itemView.setNextFocusRightId(View.NO_ID);
                } else {
                    itemView.setNextFocusRightId(trailingView.getId());
                    trailingView.setVisibility(View.VISIBLE);
                    trailingView.setImageDrawable(simpleItem.trailingIcon);
                    trailingView.setContentDescription(simpleItem.trailingDescription);
                }
            }
        }
    }

}