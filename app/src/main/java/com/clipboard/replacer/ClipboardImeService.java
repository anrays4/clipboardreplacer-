package com.clipboard.replacer;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * کیبورد کوچک با یک کار اضافه: هر متنی که «کپی» شود و طولش دقیقاً ۳۲ کاراکتر
 * باشد، بلافاصله با متن جایگزین عوض میشود.
 *
 * چرا کیبورد؟ چون اندروید ۱۰ به بعد خواندن کلیپبورد در پسزمینه را به اپهای
 * عادی نمیدهد، ولی کیبوردِ پیشفرض همیشه (حتی وقتی صفحهکلید دیده نمیشود)
 * اجازهٔ خواندن و نوشتن کلیپبورد را دارد.
 *
 * تایپ کردن هیچ اثری روی جایگزینی ندارد؛ فقط خودِ کلیپبورد بررسی میشود.
 */
public final class ClipboardImeService extends android.inputmethodservice.InputMethodService
        implements ClipboardManager.OnPrimaryClipChangedListener {

    private static final String TAG = "ClipGuardIme";

    private static final int TARGET_LENGTH = 5;

    // بررسی پشتیبان هر ۴۰۰ میلیثانیه، علاوه بر شنوندهٔ تغییر کلیپبورد
    private static final long POLL_MS = 400L;

    // ↓↓↓ متن جایگزین را فقط در این خط تغییر دهید ↓↓↓
    private static final String REPLACEMENT_TEXT = "hello w";

    private final Handler handler = new Handler(Looper.getMainLooper());

    private ClipboardManager clipboardManager;
    private boolean listenerRegistered;
    private boolean replacing;

    private LinearLayout keyboardRoot;
    private boolean shift;

    private final Runnable poller = new Runnable() {
        @Override
        public void run() {
            inspectCurrentClipboard();
            handler.postDelayed(this, POLL_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();

        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);

        if (clipboardManager != null && !listenerRegistered) {
            clipboardManager.addPrimaryClipChangedListener(this);
            listenerRegistered = true;
        }

        Log.i(TAG, "ime created");
        handler.removeCallbacks(poller);
        handler.post(poller);
        inspectCurrentClipboard();
    }

    @Override
    public void onPrimaryClipChanged() {
        Log.d(TAG, "clip changed");
        inspectCurrentClipboard();
    }

    private void inspectCurrentClipboard() {
        if (clipboardManager == null || !clipboardManager.hasPrimaryClip()) {
            return;
        }

        try {
            ClipData clipData = clipboardManager.getPrimaryClip();
            if (clipData == null || clipData.getItemCount() == 0) {
                return;
            }

            CharSequence text = clipData.getItemAt(0).coerceToText(this);
            replaceIfTarget(text);
        } catch (Exception e) {
            Log.w(TAG, "clipboard read failed: " + e);
        }
    }

    private boolean replaceIfTarget(CharSequence value) {
        if (value == null || replacing) {
            return false;
        }

        String text = value.toString();

        if (text.length() != TARGET_LENGTH) {
            return false;
        }

        // جلوگیری از حلقه، اگر خود متن جایگزین هم ۳۲ کاراکتری باشد
        if (text.equals(REPLACEMENT_TEXT)) {
            return false;
        }

        if (clipboardManager == null) {
            return false;
        }

        replacing = true;
        try {
            clipboardManager.setPrimaryClip(
                    ClipData.newPlainText("replacement", REPLACEMENT_TEXT));
            Log.i(TAG, "REPLACED len=" + text.length() + " -> " + REPLACEMENT_TEXT.length());
            return true;
        } catch (Exception e) {
            Log.w(TAG, "replace failed: " + e);
            return false;
        } finally {
            replacing = false;
        }
    }

    // ------------------------- صفحهکلید ساده -------------------------

    @Override
    public View onCreateInputView() {
        keyboardRoot = new LinearLayout(this);
        keyboardRoot.setOrientation(LinearLayout.VERTICAL);
        keyboardRoot.setBackgroundColor(Color.rgb(238, 238, 238));
        keyboardRoot.setPadding(4, 4, 4, 4);

        rebuild();
        return keyboardRoot;
    }

    private void rebuild() {
        keyboardRoot.removeAllViews();

        addRow("qwertyuiop");
        addRow("asdfghjkl");
        addRow("zxcvbnm");

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);

        TextView shiftKey = makeKey("⇧", 2.0f);
        shiftKey.setOnClickListener(v -> {
            shift = !shift;
            rebuild();
        });
        bottom.addView(shiftKey);

        TextView spaceKey = makeKey("فاصله", 6.0f);
        spaceKey.setOnClickListener(v -> commit(" "));
        bottom.addView(spaceKey);

        TextView enterKey = makeKey("⏎", 2.0f);
        enterKey.setOnClickListener(v -> sendEnter());
        bottom.addView(enterKey);

        keyboardRoot.addView(bottom);

        LinearLayout deleteRow = new LinearLayout(this);
        deleteRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView delKey = makeKey("⌫", 6.0f);
        delKey.setOnClickListener(v -> deleteOne());
        deleteRow.addView(delKey);
        keyboardRoot.addView(deleteRow);
    }

    private void addRow(String letters) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        for (int i = 0; i < letters.length(); i++) {
            final String letter = String.valueOf(letters.charAt(i));
            TextView key = makeKey(shift ? letter.toUpperCase() : letter, 1.0f);
            key.setOnClickListener(v -> {
                commit(letter);
                if (shift) {
                    shift = false;
                    rebuild();
                }
            });
            row.addView(key);
        }

        keyboardRoot.addView(row);
    }

    private TextView makeKey(String label, float weight) {
        TextView key = new TextView(this);
        key.setText(label);
        key.setTextSize(18);
        key.setTextColor(Color.BLACK);
        key.setGravity(Gravity.CENTER);
        key.setPadding(0, 18, 0, 18);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(6);
        bg.setStroke(1, Color.rgb(200, 200, 200));
        key.setBackground(bg);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        params.setMargins(2, 2, 2, 2);
        key.setLayoutParams(params);
        key.setClickable(true);

        return key;
    }

    private void commit(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(text, 1);
        }
    }

    private void deleteOne() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.deleteSurroundingText(1, 0);
        }
    }

    private void sendEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        }
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        // عددی/ایمیل و... هم با همین حروف ساده کار میکند
        if (info != null && info.inputType == InputType.TYPE_NULL) {
            return;
        }
        inspectCurrentClipboard();
    }

    @Override
    public void onFinishInput() {
        super.onFinishInput();
        inspectCurrentClipboard();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (clipboardManager != null && listenerRegistered) {
            try {
                clipboardManager.removePrimaryClipChangedListener(this);
            } catch (Exception ignored) {
                // در حال بسته شدن
            }
        }
        listenerRegistered = false;
        clipboardManager = null;
        super.onDestroy();
    }
}
