package io.github.khys.homewidgets;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Flat white cards with a thin light-gray border and no elevation
 *  shadow, matching the bundled page (#F7F8FA ground, white cards,
 *  #DCE0E4 border, navy #232F3E primary). */
final class Ui {
    static final int BG = 0xFFF7F8FA;
    static final int CARD = 0xFFFFFFFF;
    static final int BORDER = 0xFFDCE0E4;
    static final int INK = 0xFF232F3E;
    static final int MUTED = 0xFF757575;

    private Ui() {}

    static int dp(Activity activity, int value) {
        return Math.round(value
                * activity.getResources().getDisplayMetrics().density);
    }

    static LinearLayout column(Activity activity) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams matchWrapTop(Activity activity,
                                                  int topDp) {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(activity, topDp);
        return params;
    }

    static GradientDrawable rounded(int fill, int stroke, float radiusDp,
                                    Activity activity) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(activity, Math.round(radiusDp)));
        if (stroke != 0) {
            drawable.setStroke(Math.max(1, dp(activity, 1)), stroke);
        }
        return drawable;
    }

    static LinearLayout card(Activity activity) {
        LinearLayout card = column(activity);
        card.setBackground(rounded(CARD, BORDER, 11, activity));
        int pad = dp(activity, 12);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }

    static TextView text(Activity activity, String value, float sizeSp,
                         int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(view.getTypeface(), Typeface.BOLD);
        }
        return view;
    }

    static Button primaryButton(Activity activity, String label) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(15);
        button.setTextColor(0xFFFFFFFF);
        button.setAllCaps(false);
        button.setBackground(rounded(INK, INK, 11, activity));
        button.setStateListAnimator(null);
        button.setMinHeight(dp(activity, 48));
        return button;
    }

    static Button plainButton(Activity activity, String label) {
        Button button = new Button(activity);
        button.setText(label);
        button.setTextSize(15);
        button.setTextColor(INK);
        button.setAllCaps(false);
        button.setBackground(rounded(CARD, BORDER, 11, activity));
        button.setStateListAnimator(null);
        button.setMinHeight(dp(activity, 48));
        return button;
    }

    /** Status-bar / navigation-bar insets so content never slides
     *  under the system bars (edge-to-edge on targetSdk 36). */
    static void applyInsets(final View root, final Activity activity) {
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0,
                    insets.getSystemWindowInsetTop(), 0,
                    insets.getSystemWindowInsetBottom());
            return insets;
        });
    }
}
