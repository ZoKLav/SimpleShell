package com.zoeykl.simpleshell;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import java.util.Locale;

/** SimplePlayer MainActivity's view and drawable builders adapted to a desktop pane. */
final class PlayerSkin {
    final Desk desk;
    final int accent=Color.rgb(229,57,53);
    static final int BG = Color.rgb(18, 19, 23);
    static final int BG_BOTTOM = Color.rgb(10, 11, 14);
    static final int SURFACE = Color.rgb(31, 33, 39);
    static final int SURFACE_DARK = Color.rgb(23, 24, 29);
    static final int SURFACE_RAISED = Color.rgb(45, 48, 56);
    static final int SURFACE_GLOW = Color.rgb(58, 61, 70);
    static final int STROKE = Color.rgb(68, 72, 82);
    static final int STROKE_SOFT = Color.rgb(43, 46, 54);
    static final int TEXT_MUTED = Color.rgb(176, 181, 193);
    static final int TEXT_DIM = Color.rgb(132, 138, 152);

    PlayerSkin(Desk desk){this.desk=desk;}
    int dp(int n){return desk.dp(n);}

    TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(desk.c);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    TextView sectionTitle(String value) {
        TextView title = text(value.toUpperCase(Locale.US), 12, accent, true);
        title.setLetterSpacing(0.10f);
        title.setPadding(dp(8), dp(20), dp(8), dp(9));
        return title;
    }

    EditText input(String value, String hint) {
        EditText edit = new EditText(desk.c);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        edit.setSingleLine(true);
        edit.setText(value == null ? "" : value);
        edit.setHint(hint);
        edit.setTextColor(Color.WHITE);
        edit.setHintTextColor(TEXT_DIM);
        edit.setSelectAllOnFocus(true);
        edit.setPadding(dp(10), 0, dp(10), 0);
        edit.setBackground(makeGradientRect(SURFACE_DARK, SURFACE, 0, STROKE, 1));
        return edit;
    }

    TextView pill(String label, boolean selected) {
        TextView view = text(label, 13, selected ? Color.WHITE : TEXT_MUTED, true);
        view.setGravity(Gravity.CENTER);
        view.setLetterSpacing(0.02f);
        if (selected) {
            view.setBackground(makeGradientRect(brighten(accent, 0.18f), darken(accent, 0.18f), 0, accent, 1));
        } else {
            view.setBackground(makeGradientRect(SURFACE_RAISED, SURFACE_DARK, 0, STROKE_SOFT, 1));
        }
        return view;
    }

    Button button(String label) {
        Button b = new Button(desk.c);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(12);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setBackground(makeGradientRect(SURFACE_GLOW, SURFACE_DARK, 0, darken(accent, 0.12f), 1));
        return b;
    }

    Button filledButton(String label) {
        Button b = new Button(desk.c);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setBackground(makeGradientRect(brighten(accent, 0.24f), darken(accent, 0.18f), 0, accent, 1));
        return b;
    }

    GradientDrawable makeGradientRect(int topColor, int bottomColor, int radius, int strokeColor, int strokeWidthDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topColor, bottomColor});
        d.setCornerRadius(radius);
        d.setStroke(dp(strokeWidthDp), strokeColor);
        return d;
    }

    GradientDrawable makeAppBackground() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG, BG_BOTTOM});
    }

    GradientDrawable makeHeaderBackground() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{SURFACE_DARK, BG});
    }

    GradientDrawable makeHorizontalAccentGradient() {
        return new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accent, darken(accent, 0.55f), BG});
    }

    GradientDrawable makeAlbumPlaceholder() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{SURFACE_GLOW, SURFACE_DARK, BG_BOTTOM});
    }

    int brighten(int color, float amount) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        r = Math.min(255, (int) (r + (255 - r) * amount));
        g = Math.min(255, (int) (g + (255 - g) * amount));
        b = Math.min(255, (int) (b + (255 - b) * amount));
        return Color.rgb(r, g, b);
    }

    int darken(int color, float amount) {
        int r = Math.max(0, (int) (Color.red(color) * (1f - amount)));
        int g = Math.max(0, (int) (Color.green(color) * (1f - amount)));
        int b = Math.max(0, (int) (Color.blue(color) * (1f - amount)));
        return Color.rgb(r, g, b);
    }
}
