package com.korazol.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** The home-screen exit confirmation; deliberately independent of the WebView. */
final class ExitConfirmDialog {
    private static final int TEXT = 0xfff5f7ff;
    private static final int MUTED = 0xffc4d1e8;
    private static final int BORDER = 0xff495d85;
    private static final int SKY = 0xffa6eaff;
    private static final int LAVENDER = 0xffc6b4ff;

    private ExitConfirmDialog() {}

    static Dialog create(Activity activity, boolean english, Runnable onExit) {
        Configuration config = new Configuration(activity.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(english ? "en" : "ar"));
        Context copy = activity.createConfigurationContext(config);
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setLayoutDirection(english ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
        card.setPadding(dp(activity, 20), dp(activity, 15), dp(activity, 20), dp(activity, 21));
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xff23223d, 0xff142237, 0xff101929});
        surface.setCornerRadius(dp(activity, 24));
        surface.setStroke(dp(activity, 1), BORDER);
        card.setBackground(surface);

        View accent = new View(activity);
        GradientDrawable line = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{LAVENDER, SKY});
        line.setCornerRadius(dp(activity, 4));
        accent.setBackground(line);
        card.addView(accent, new LinearLayout.LayoutParams(dp(activity, 45), dp(activity, 3)));
        accent.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        ImageView logo = new ImageView(activity);
        logo.setImageResource(R.drawable.korazol_icon);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams logoSize = new LinearLayout.LayoutParams(dp(activity, 60), dp(activity, 60));
        logoSize.topMargin = dp(activity, 15);
        card.addView(logo, logoSize);

        TextView title = copyText(activity, copy.getString(R.string.exit_title), 22, TEXT, true);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        addText(card, title, 12);
        TextView body = copyText(activity, copy.getString(R.string.exit_body), 14, MUTED, false);
        body.setLineSpacing(dp(activity, 2), 1.1f);
        addText(card, body, 5);

        float width = activity.getResources().getDisplayMetrics().widthPixels /
            activity.getResources().getDisplayMetrics().density;
        boolean stacked = width < 350 || config.fontScale > 1.25f;
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionRow = new LinearLayout.LayoutParams(-1, -2);
        actionRow.topMargin = dp(activity, 19);
        card.addView(actions, actionRow);

        Button keep = action(activity, copy.getString(R.string.exit_stay), true);
        keep.setOnClickListener(view -> dialog.dismiss());
        Button exit = action(activity, copy.getString(R.string.exit_leave), false);
        exit.setOnClickListener(view -> { dialog.dismiss(); onExit.run(); });
        actions.addView(keep, new LinearLayout.LayoutParams(stacked ? -1 : 0, -2, stacked ? 0 : 1));
        LinearLayout.LayoutParams exitSize = new LinearLayout.LayoutParams(stacked ? -1 : 0, -2, stacked ? 0 : 1);
        if (stacked) exitSize.topMargin = dp(activity, 8);
        else exitSize.setMarginStart(dp(activity, 8));
        actions.addView(exit, exitSize);

        ScrollView viewport = new ScrollView(activity);
        viewport.setFillViewport(false);
        viewport.setClipToPadding(false);
        viewport.addView(card, new ScrollView.LayoutParams(-1, -2));
        dialog.setContentView(viewport);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.67f);
        }
        return dialog;
    }

    static void applyWidth(Activity activity, Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        int available = activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 36);
        window.setLayout(Math.min(available, dp(activity, 370)), WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private static TextView copyText(Context context, String value, int size, int color, boolean bold) {
        TextView text = new TextView(context);
        text.setGravity(Gravity.CENTER);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return text;
    }

    private static void addText(LinearLayout target, TextView text, int marginTop) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(target.getContext(), marginTop);
        target.addView(text, params);
    }

    private static Button action(Context context, String label, boolean primary) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(15);
        button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        button.setTextColor(primary ? 0xff0b2538 : TEXT);
        button.setGravity(Gravity.CENTER);
        button.setMinimumHeight(dp(context, 52));
        button.setMinHeight(dp(context, 52));
        button.setPadding(dp(context, 10), dp(context, 9), dp(context, 10), dp(context, 9));
        button.setStateListAnimator(null);
        button.setBackgroundTintList(null);
        GradientDrawable surface = new GradientDrawable();
        surface.setCornerRadius(dp(context, 13));
        surface.setColor(primary ? SKY : 0xff202c43);
        if (!primary) surface.setStroke(dp(context, 1), BORDER);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(primary ? 0x3310213e : 0x449cecff), surface, null));
        return button;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
