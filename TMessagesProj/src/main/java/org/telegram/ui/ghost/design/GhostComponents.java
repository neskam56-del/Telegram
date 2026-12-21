package org.telegram.ui.ghost.design;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import static org.telegram.ui.ghost.design.GhostUI.*;

/** Reusable native Ghost UI 2.0 building blocks. */
public final class GhostComponents {

    private GhostComponents() {}

    public interface GlassRenderer {
        void draw(Canvas canvas, View target, RectF bounds, float radiusDp, float alpha);
    }

    /** Glass card that draws the shared Liquid Glass / flat surface behind its children. */
    public static class GhostGlassCard extends LinearLayout {
        private final GlassRenderer renderer;
        private final float radiusDp;
        private final RectF bounds = new RectF();

        public GhostGlassCard(Context context, GlassRenderer renderer, float radiusDp) {
            super(context);
            this.renderer = renderer;
            this.radiusDp = radiusDp;
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            setClipToPadding(false);
            if (renderer == null) {
                setBackground(glass(context, GLASS, radiusDp));
            }
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            if (renderer != null && getWidth() > 0 && getHeight() > 0) {
                bounds.set(0, 0, getWidth(), getHeight());
                renderer.draw(canvas, this, bounds, radiusDp, getAlpha());
            }
            super.dispatchDraw(canvas);
        }
    }

    /** A settings row with optional value text, chevron and switch. */
    public static class SettingRow extends LinearLayout {
        public SettingRow(Context context) {
            super(context);
        }

        public TextView titleView;
        public TextView subtitleView;
        public TextView valueView;
        public GhostSwitch toggle;
    }

    public static LinearLayout group(Context context, GlassRenderer renderer) {
        GhostGlassCard group = new GhostGlassCard(context, renderer, 24);
        int padding = dp(context, 3);
        group.setPadding(0, padding, 0, padding);
        return group;
    }

    public static TextView section(Context context, String title) {
        TextView label = text(context, title, 12, 0xFFADA8C4, true);
        label.setLetterSpacing(0.035f);
        label.setPadding(dp(context, 12), dp(context, 28), dp(context, 12), dp(context, 14));
        return label;
    }

    public static TextView sectionCompact(Context context, String title) {
        TextView label = text(context, title, 12, 0xFFADA8C4, true);
        label.setLetterSpacing(0.035f);
        label.setPadding(dp(context, 14), dp(context, 20), dp(context, 14), dp(context, 10));
        return label;
    }

    public static void divider(LinearLayout parent) {
        if (parent == null || parent.getChildCount() == 0) {
            return;
        }
        Context context = parent.getContext();
        View separator = new View(context);
        separator.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, dp(context, 0.5f))
        );
        params.setMarginStart(dp(context, 62));
        params.setMarginEnd(dp(context, 14));
        parent.addView(separator, params);
    }

    public static FrameLayout iconBox(Context context, GhostIconView.Icon icon) {
        FrameLayout frame = new FrameLayout(context);
        frame.setBackground(rounded(context, ICON_BACKGROUND, 10));
        GhostIconView iconView = new GhostIconView(context, icon, ICON);
        frame.addView(iconView, new FrameLayout.LayoutParams(
                dp(context, ICON_SIZE), dp(context, ICON_SIZE), Gravity.CENTER));
        return frame;
    }

    public static SettingRow row(Context context, GhostIconView.Icon icon, String title,
                                 String subtitle, String value, Runnable action) {
        SettingRow row = new SettingRow(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, subtitle == null ? 57 : 68));
        row.setPadding(dp(context, 15), dp(context, 7), dp(context, 13), dp(context, 7));

        row.addView(iconBox(context, icon), new LinearLayout.LayoutParams(dp(context, ICON_BOX), dp(context, ICON_BOX)));

        LinearLayout labels = vertical(context);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        row.titleView = text(context, title, 15.5f, TEXT, false);
        labels.addView(row.titleView, full());
        if (subtitle != null) {
            row.subtitleView = text(context, subtitle, 12f, SECONDARY, false);
            labels.addView(row.subtitleView, full(context, 3));
        }
        LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelsParams.setMarginStart(dp(context, 12));
        labelsParams.setMarginEnd(dp(context, 6));
        row.addView(labels, labelsParams);

        if (value != null && !value.isEmpty()) {
            row.valueView = text(context, value, 12.5f, SECONDARY, false);
            row.valueView.setMaxWidth(dp(context, 120));
            row.valueView.setSingleLine(true);
            row.valueView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.valueView.setPadding(0, 0, dp(context, 10), 0);
            row.addView(row.valueView);
        }

        GhostIconView chevron = new GhostIconView(context, GhostIconView.Icon.CHEVRON, 0xFF9699AB);
        if (context.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            chevron.setScaleX(-1f);
        }
        chevron.setTag("chevron");
        row.addView(chevron, new LinearLayout.LayoutParams(dp(context, 15), dp(context, 15)));

        clickable(row, action);
        return row;
    }

    public static SettingRow switchRow(Context context, GhostIconView.Icon icon, String title,
                                       String subtitle, boolean checked,
                                       GhostSwitch.OnChangedListener listener) {
        SettingRow row = row(context, icon, title, subtitle, null, null);
        for (int i = row.getChildCount() - 1; i >= 0; i--) {
            if ("chevron".equals(row.getChildAt(i).getTag())) {
                row.removeViewAt(i);
                break;
            }
        }
        GhostSwitch toggle = new GhostSwitch(context, checked);
        toggle.setContentDescription(title);
        toggle.setOnChangedListener(listener);
        row.toggle = toggle;
        row.addView(toggle, new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> toggle.toggle());
        return row;
    }

    public static FrameLayout hero(Context context, boolean versionCard, String subtitle, Runnable action) {
        FrameLayout card = new FrameLayout(context);
        card.setBackground(GhostUI.hero(context));
        card.setClipToOutline(true);
        card.setMinimumHeight(dp(context, versionCard ? 151 : 124));

        GhostIconView watermark = new GhostIconView(context, GhostIconView.Icon.GHOST, GHOST_WATERMARK);
        watermark.setStrokeWidthDp(1.8f);
        watermark.setRotation(-15f);
        FrameLayout.LayoutParams watermarkParams = new FrameLayout.LayoutParams(
                dp(context, 126), dp(context, 126), Gravity.END | Gravity.CENTER_VERTICAL);
        watermarkParams.setMarginEnd(-dp(context, 3));
        card.addView(watermark, watermarkParams);

        LinearLayout content = vertical(context);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(context, 20), dp(context, 18), dp(context, 14), dp(context, 18));

        if (!versionCard) {
            GhostIconView smallGhost = new GhostIconView(context, GhostIconView.Icon.GHOST, 0xFFFFFFFF);
            content.addView(smallGhost, new LinearLayout.LayoutParams(dp(context, 23), dp(context, 23)));
            content.addView(space(context, 9));
        }

        TextView title = text(context, "Ghostgram", 23, 0xFFFFFFFF, true);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        title.setLetterSpacing(-0.035f);
        content.addView(title);

        TextView description = text(context, subtitle, 13, 0xFFE3DFFF, false);
        content.addView(description, full(context, 7));

        if (versionCard) {
            TextView button = text(context, "Проверить обновления", 14, 0xFFFFFFFF, true);
            button.setGravity(Gravity.CENTER);
            button.setBackground(rounded(context, 0x24FFFFFF, 13));
            button.setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10));
            button.setMinimumHeight(dp(context, 40));
            LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            buttonParams.topMargin = dp(context, 14);
            content.addView(button, buttonParams);
            clickable(button, action);
        } else {
            clickable(card, action);
        }

        card.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL
        ));
        return card;
    }

    public static LinearLayout quickTile(Context context, GlassRenderer renderer,
                                         GhostIconView.Icon icon, String title,
                                         String description, Runnable action) {
        GhostGlassCard tile = new GhostGlassCard(context, renderer, 24);
        tile.setMinimumHeight(dp(context, 120));
        tile.setPadding(dp(context, 16), dp(context, 16), dp(context, 12), dp(context, 15));

        GhostIconView iconView = new GhostIconView(context, icon, ICON);
        tile.addView(iconView, new LinearLayout.LayoutParams(dp(context, 27), dp(context, 27)));

        TextView titleView = text(context, title, 15.5f, TEXT, true);
        tile.addView(titleView, full(context, 12));

        TextView subtitleView = text(context, description, 12, SECONDARY, false);
        tile.addView(subtitleView, full(context, 10));

        clickable(tile, action);
        return tile;
    }

    public static LinearLayout quickTiles(Context context, View left, View right) {
        LinearLayout layout = horizontal(context);
        layout.setBaselineAligned(false);
        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
                0, dp(context, 120), 1f);
        leftParams.setMarginEnd(dp(context, 6));
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
                0, dp(context, 120), 1f);
        rightParams.setMarginStart(dp(context, 6));
        layout.addView(left, leftParams);
        layout.addView(right, rightParams);
        return layout;
    }

    public static FrameLayout circleButton(Context context, GhostIconView.Icon icon,
                                           String description, Runnable action) {
        FrameLayout container = new FrameLayout(context);
        if (description != null) {
            container.setContentDescription(description);
        }
        FrameLayout circle = new FrameLayout(context);
        circle.setBackground(rounded(context, 0x13FFFFFF, 22));
        GhostIconView image = new GhostIconView(context, icon, TEXT);
        circle.addView(image, new FrameLayout.LayoutParams(dp(context, 21), dp(context, 21), Gravity.CENTER));
        container.addView(circle, new FrameLayout.LayoutParams(dp(context, 44), dp(context, 44), Gravity.CENTER));
        clickable(container, action);
        return container;
    }

    public static GhostUI.GhostIconButton iconButton(Context context, GhostIconView.Icon icon, int accent) {
        return new GhostUI.GhostIconButton(context, icon, accent);
    }

    public static LinearLayout toolbar(Context context, String title, Runnable back, Runnable search) {
        LinearLayout toolbar = horizontal(context);
        toolbar.setMinimumHeight(dp(context, 66));
        toolbar.addView(circleButton(context, GhostIconView.Icon.BACK, "Назад", back),
                new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        TextView titleView = text(context, title, 20, TEXT, true);
        titleView.setPadding(dp(context, 10), 0, 0, 0);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        toolbar.addView(titleView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (search != null) {
            toolbar.addView(circleButton(context, GhostIconView.Icon.SEARCH, "Поиск", search),
                    new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        } else {
            toolbar.addView(new View(context), new LinearLayout.LayoutParams(dp(context, 6), dp(context, 48)));
        }
        return toolbar;
    }

    public static void addRow(LinearLayout parent, Context context, GhostIconView.Icon icon,
                              String title, String subtitle, String value, Runnable action) {
        divider(parent);
        parent.addView(row(context, icon, title, subtitle, value, action), full());
    }

    public static void addSwitchRow(LinearLayout parent, Context context, GhostIconView.Icon icon,
                                    String title, String subtitle, boolean checked,
                                    GhostSwitch.OnChangedListener listener) {
        divider(parent);
        parent.addView(switchRow(context, icon, title, subtitle, checked, listener), full());
    }

    public static GradientDrawable round(Context context, int color, float radiusDp) {
        return rounded(context, color, radiusDp);
    }
}
