package cn.daoer.attendanceassistant.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class UiKit {
    public static final int PURPLE = Color.rgb(93, 32, 210);
    public static final int PURPLE_DARK = Color.rgb(54, 13, 130);
    public static final int TEXT_PRIMARY = Color.rgb(35, 31, 42);
    public static final int TEXT_SECONDARY = Color.rgb(104, 98, 115);
    public static final int BACKGROUND = Color.rgb(246, 244, 249);
    public static final int GREEN = Color.rgb(29, 155, 96);
    public static final int RED = Color.rgb(198, 55, 68);

    private UiKit() {
    }

    public static LinearLayout mountScreen(
            Activity activity,
            String title,
            String subtitle,
            boolean showBack
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            activity.getWindow().setStatusBarColor(PURPLE_DARK);
        }

        LinearLayout screen = new LinearLayout(activity);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(BACKGROUND);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 12), dp(activity, 14), dp(activity, 16), dp(activity, 14));
        header.setBackgroundColor(PURPLE_DARK);

        if (showBack) {
            TextView back = new TextView(activity);
            back.setText("‹");
            back.setTextColor(Color.WHITE);
            back.setTextSize(34);
            back.setGravity(Gravity.CENTER);
            back.setContentDescription("返回");
            back.setOnClickListener(v -> activity.finish());
            header.addView(back, new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 48)));
        }

        LinearLayout titles = new LinearLayout(activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = text(activity, title, 22, Color.WHITE, true);
        titles.addView(titleView);
        if (subtitle != null && !subtitle.trim().isEmpty()) {
            TextView subtitleView = text(activity, subtitle, 12, Color.rgb(226, 214, 255), false);
            subtitleView.setPadding(0, dp(activity, 2), 0, 0);
            titles.addView(subtitleView);
        }
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        screen.addView(header);

        ScrollView scrollView = new ScrollView(activity);
        scrollView.setFillViewport(true);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 28));
        scrollView.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        screen.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1
        ));
        activity.setContentView(screen);
        return body;
    }

    public static TextView sectionTitle(Context context, String title) {
        TextView view = text(context, title, 16, TEXT_PRIMARY, true);
        view.setPadding(dp(context, 4), dp(context, 12), dp(context, 4), dp(context, 8));
        return view;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 16), dp(context, 15), dp(context, 16), dp(context, 15));
        card.setBackground(rounded(Color.WHITE, dp(context, 12)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            card.setElevation(dp(context, 2));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, 0, 0, dp(context, 10));
        card.setLayoutParams(params);
        return card;
    }

    public static View navigationCard(
            Context context,
            String badge,
            String title,
            String description,
            View.OnClickListener listener
    ) {
        LinearLayout card = card(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(context, 78));

        TextView badgeView = text(context, badge, 18, Color.WHITE, true);
        badgeView.setGravity(Gravity.CENTER);
        badgeView.setBackground(rounded(PURPLE, dp(context, 11)));
        card.addView(badgeView, new LinearLayout.LayoutParams(dp(context, 46), dp(context, 46)));

        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(dp(context, 14), 0, dp(context, 8), 0);
        copy.addView(text(context, title, 17, TEXT_PRIMARY, true));
        TextView descriptionView = text(context, description, 13, TEXT_SECONDARY, false);
        descriptionView.setPadding(0, dp(context, 4), 0, 0);
        copy.addView(descriptionView);
        card.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView arrow = text(context, "›", 30, PURPLE, false);
        arrow.setGravity(Gravity.CENTER);
        card.addView(arrow, new LinearLayout.LayoutParams(dp(context, 28), dp(context, 48)));
        card.setOnClickListener(listener);
        card.setClickable(true);
        return card;
    }

    public static Button primaryButton(Context context, String label) {
        Button button = new Button(context);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setMinHeight(dp(context, 50));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            button.setBackgroundTintList(ColorStateList.valueOf(PURPLE));
        } else {
            button.setBackground(rounded(PURPLE, dp(context, 8)));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, dp(context, 6), 0, dp(context, 6));
        button.setLayoutParams(params);
        return button;
    }

    public static Button secondaryButton(Context context, String label) {
        Button button = new Button(context);
        button.setText(label);
        button.setTextColor(PURPLE);
        button.setTextSize(15);
        button.setAllCaps(false);
        button.setMinHeight(dp(context, 48));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            button.setBackgroundTintList(ColorStateList.valueOf(Color.WHITE));
        } else {
            button.setBackground(rounded(Color.WHITE, dp(context, 8)));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, dp(context, 4), 0, dp(context, 4));
        button.setLayoutParams(params);
        return button;
    }

    public static TextView text(
            Context context,
            String value,
            float size,
            int color,
            boolean bold
    ) {
        TextView textView = new TextView(context);
        textView.setText(value);
        textView.setTextSize(size);
        textView.setTextColor(color);
        textView.setLineSpacing(0, 1.15f);
        if (bold) {
            textView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return textView;
    }

    public static GradientDrawable rounded(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
