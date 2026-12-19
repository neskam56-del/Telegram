package org.telegram.ui.ghost.design;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.ui.Components.SeekBarView;

/** Styled slider row used by Ghost UI settings screens. */
public class GhostSliderRow extends LinearLayout {

    public interface OnValueListener {
        void onValueChanged(int value, boolean stop);
    }

    private final TextView titleView;
    private final SeekBarView seekBar;
    private final int min;
    private final int max;
    private final String name;
    private final String unit;
    private final OnValueListener listener;
    private int currentValue;

    public GhostSliderRow(Context context, String name, int min, int max, String unit, int value,
                          OnValueListener listener) {
        super(context);
        this.name = name;
        this.min = min;
        this.max = max;
        this.unit = unit;
        this.listener = listener;
        setOrientation(VERTICAL);
        setMinimumHeight(GhostUI.dp(context, 76));
        setPadding(GhostUI.dp(context, 15), GhostUI.dp(context, 10), GhostUI.dp(context, 15), GhostUI.dp(context, 6));

        titleView = GhostUI.text(context, "", 15.5f, GhostUI.TEXT, false);
        addView(titleView, GhostUI.full());

        seekBar = new SeekBarView(context);
        seekBar.setReportChanges(true);
        seekBar.setDelegate(new SeekBarView.SeekBarViewDelegate() {
            @Override
            public void onSeekBarDrag(boolean stop, float progress) {
                if (!seekBar.isEnabled()) {
                    return;
                }
                int value = min + Math.round(Math.max(0f, Math.min(1f, progress)) * (max - min));
                currentValue = value;
                updateTitle();
                if (GhostSliderRow.this.listener != null) {
                    GhostSliderRow.this.listener.onValueChanged(value, stop);
                }
            }

            @Override
            public CharSequence getContentDescription() {
                return titleView.getText();
            }
        });
        addView(seekBar, new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                GhostUI.dp(context, 38)));
        setValue(value, false);
    }

    public void setValue(int value, boolean notify) {
        currentValue = Math.max(min, Math.min(max, value));
        updateTitle();
        float progress = max == min ? 0f : (currentValue - min) / (float) (max - min);
        seekBar.setProgress(progress);
        if (notify && listener != null) {
            listener.onValueChanged(currentValue, true);
        }
    }

    public int getValue() {
        return currentValue;
    }

    public void setRowEnabled(boolean enabled) {
        seekBar.setEnabled(enabled);
        setAlpha(enabled ? 1f : 0.45f);
    }

    private void updateTitle() {
        titleView.setText(name + ": " + currentValue + unit);
    }
}
