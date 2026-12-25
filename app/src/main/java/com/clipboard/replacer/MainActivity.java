package com.clipboard.replacer;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.provider.Settings.Secure;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** صفحهٔ فعالسازی: وضعیت سرویس را نشان میدهد و به تنظیمات دسترسیپذیری میبرد. */
public final class MainActivity extends Activity {

    private TextView statusView;
    private TextView imeStatusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(48, 48, 48, 48);
        layout.setLayoutDirection(ViewGroup.LAYOUT_DIRECTION_RTL);

        TextView title = new TextView(this);
        title.setText("محافظ کلیپبورد");
        title.setTextSize(24);
        title.setTextColor(Color.BLACK);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, 32);
        layout.addView(title);

        TextView instructions = new TextView(this);
        instructions.setText(
                "برای شروع، دکمهٔ فعالسازی را لمس کنید. " +
                "در صفحهٔ بازشده، «محافظ کلیپبورد» را انتخاب و دسترسی را تأیید کنید.\n\n" +
                "پس از فعالسازی، متنهای ۳۲ کاراکتری کپیشده بررسی و در صورت امکان جایگزین میشوند."
        );
        instructions.setTextSize(16);
        instructions.setGravity(Gravity.CENTER);
        instructions.setPadding(0, 0, 0, 32);
        layout.addView(instructions);

        statusView = new TextView(this);
        statusView.setTextSize(17);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, 0, 0, 32);
        layout.addView(statusView);

        Button enableButton = new Button(this);
        enableButton.setText("فعالسازی دسترسی");
        enableButton.setOnClickListener(v -> openAccessibilitySettings());
        layout.addView(enableButton);

        TextView imeTitle = new TextView(this);
        imeTitle.setText("\nراه دوم (تضمینی): کیبورد");
        imeTitle.setTextSize(18);
        imeTitle.setGravity(Gravity.CENTER);
        imeTitle.setPadding(0, 24, 0, 8);
        layout.addView(imeTitle);

        TextView imeHelp = new TextView(this);
        imeHelp.setText(
                "کیبورد پیشفرض گوشی همیشه میتواند کلیپبورد را بخواند، " +
                "حتی وقتی هیچ برنامهای باز نیست. با فعال کردن این کیبورد، " +
                "هر متن ۳۲ کاراکتری که کپی کنید فوراً جایگزین میشود."
        );
        imeHelp.setTextSize(14);
        imeHelp.setGravity(Gravity.CENTER);
        layout.addView(imeHelp);

        imeStatusView = new TextView(this);
        imeStatusView.setTextSize(17);
        imeStatusView.setGravity(Gravity.CENTER);
        imeStatusView.setPadding(0, 12, 0, 12);
        layout.addView(imeStatusView);

        Button imeEnableButton = new Button(this);
        imeEnableButton.setText("فعالسازی کیبورد");
        imeEnableButton.setOnClickListener(v -> openInputMethodSettings());
        layout.addView(imeEnableButton);

        Button imePickerButton = new Button(this);
        imePickerButton.setText("انتخاب کیبورد فعلی");
        imePickerButton.setOnClickListener(v -> showInputMethodPicker());
        layout.addView(imePickerButton);

        TextView restrictedHelp = new TextView(this);
        restrictedHelp.setText(
                "\nاگر گزینهٔ دسترسی غیرفعال بود، از تنظیمات گوشی وارد «اطلاعات برنامه» شوید، " +
                "منوی سهنقطه را باز کرده و «Allow restricted settings» را انتخاب کنید."
        );
        restrictedHelp.setTextSize(13);
        restrictedHelp.setGravity(Gravity.CENTER);
        layout.addView(restrictedHelp);

        setContentView(layout);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
    }

    private void updateStatus() {
        updateImeStatus();

        if (isAccessibilityServiceEnabled()) {
            statusView.setText("سرویس فعال است");
            statusView.setTextColor(Color.rgb(0, 130, 60));
        } else {
            statusView.setText("سرویس غیرفعال است");
            statusView.setTextColor(Color.rgb(190, 30, 30));
        }
    }

    private boolean isAccessibilityServiceEnabled() {
        try {
            int accessibilityEnabled = Settings.Secure.getInt(
                    getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    0
            );

            if (accessibilityEnabled != 1) {
                return false;
            }

            String enabledServices = Settings.Secure.getString(
                    getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );

            if (TextUtils.isEmpty(enabledServices)) {
                return false;
            }

            ComponentName expectedComponent = new ComponentName(
                    this,
                    ClipboardGuardService.class
            );

            TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
            splitter.setString(enabledServices);

            while (splitter.hasNext()) {
                String flattenedName = splitter.next();
                ComponentName enabledComponent = ComponentName.unflattenFromString(flattenedName);
                if (expectedComponent.equals(enabledComponent)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
            // وضعیت نامشخص
        }

        return false;
    }

    private void updateImeStatus() {
        String current = Secure.getString(
                getContentResolver(),
                Secure.DEFAULT_INPUT_METHOD
        );

        if (current != null && current.startsWith(getPackageName() + "/")) {
            imeStatusView.setText("کیبورد فعال است");
            imeStatusView.setTextColor(Color.rgb(0, 130, 60));
        } else {
            imeStatusView.setText("کیبورد فعال نیست");
            imeStatusView.setTextColor(Color.rgb(190, 30, 30));
        }
    }

    private void openInputMethodSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
        } catch (ActivityNotFoundException exception) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void showInputMethodPicker() {
        try {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager)
                            getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showInputMethodPicker();
            }
        } catch (Exception ignored) {
            // در این گوشی قابل نمایش نیست
        }
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (ActivityNotFoundException exception) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }
}
