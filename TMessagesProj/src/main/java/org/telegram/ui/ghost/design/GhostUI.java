package org.telegram.ui.ghost.design;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.ghostgram.GhostConfig;

/** Ghost UI 2.0 design tokens and small view helpers. */
public final class GhostUI {

    private GhostUI() {}

    public static final int BACKGROUND = 0xFF101116;
    public static final int SURFACE = 0xFF1D1E27;

    public static final int TEXT = 0xFFF5F4FA;
    public static final int SECONDARY = 0xFFA9AAB9;
    public static final int MUTED = 0xFF9294A6;

    public static final int ACCENT = 0xFFA493FF;
    public static final int ACCENT_LIGHT = 0xFFC2B5FF;
    public static final int ICON = 0xFFB6A5FF;

    public static final int GLASS = 0x55161721;
    public static final int GLASS_BORDER = 0x18FFFFFF;

    public static final int ICON_BACKGROUND = 0x10FFFFFF;
    public static final int DIVIDER = 0x12FFFFFF;

    public static final int HERO_START = 0xFF6049B4;
    public static final int HERO_MIDDLE = 0xFF4C3E84;
    public static final int HERO_END = 0xFF38314F;

    public static final int SWITCH_OFF = 0x38A0A3B2;
    public static final int GHOST_WATERMARK = 0x1CFFFFFF;

    public static final int CARD_RADIUS = 24;
    public static final int SCREEN_PADDING = 14;
    public static final int ROW_HEIGHT = 57;
    public static final int ICON_SIZE = 19;
    public static final int ICON_BOX = 32;

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static boolean animationsEnabled() {
        if (!GhostConfig.ghostUiAnimations) {
            return false;
        }
        return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    public static GradientDrawable rounded(Context context, int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    public static GradientDrawable glass(Context context, int color, float radiusDp) {
        GradientDrawable drawable = rounded(context, color, radiusDp);
        drawable.setStroke(Math.max(1, dp(context, 0.7f)), GLASS_BORDER);
        return drawable;
    }

    public static GradientDrawable hero(Context context) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{HERO_START, HERO_MIDDLE, HERO_END}
        );
        drawable.setCornerRadius(dp(context, CARD_RADIUS));
        drawable.setStroke(Math.max(1, dp(context, 0.7f)), 0x20FFFFFF);
        return drawable;
    }

    public static TextView text(Context context, CharSequence value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    public static LinearLayout vertical(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public static LinearLayout horizontal(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    public static LinearLayout.LayoutParams full() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    public static LinearLayout.LayoutParams full(Context context, int topMarginDp) {
        LinearLayout.LayoutParams params = full();
        params.topMargin = dp(context, topMarginDp);
        return params;
    }

    public static View space(Context context, float heightDp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, heightDp)
        ));
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    public static void clickable(View view, Runnable action) {
        if (action == null) {
            return;
        }
        view.setClickable(true);
        view.setFocusable(true);
        view.setOnClickListener(v -> action.run());
        view.setOnTouchListener((v, event) -> {
            if (!animationsEnabled()) {
                return false;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.98f).scaleY(0.98f).setDuration(100).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }
}
