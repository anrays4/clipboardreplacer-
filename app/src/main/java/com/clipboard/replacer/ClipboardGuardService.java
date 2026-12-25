package com.clipboard.replacer;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/**
 * سرویس اصلی: فقط کلیپبورد واقعی را هر ۲۵۰ میلیثانیه بررسی میکند.
 *
 * نکتهٔ مهم: متنِ تایپشده روی صفحه هرگز بررسی نمیشود؛ چون کاربر
 * فقط «کپی» را میخواهد، نه تایپ. پس رویدادهای دسترسیپذیری
 * هیچ متنی را جایگزین نمیکنند.
 */
public final class ClipboardGuardService extends AccessibilityService
        implements ClipboardManager.OnPrimaryClipChangedListener {

    private static final String TAG = "ClipGuard";

    private static final int TARGET_LENGTH = 5;

    // فاصلهٔ بررسی: ۲۵۰ میلیثانیه. اگر باتری مهمتر است ۴۰۰ بگذار.
    private static final long POLL_MS = 250L;

    // ↓↓↓ متن جایگزین را فقط در این خط تغییر دهید ↓↓↓
    private static final String REPLACEMENT_TEXT = "thanks!!!";

    private final Handler handler = new Handler(Looper.getMainLooper());

    private ClipboardManager clipboardManager;
    private boolean listenerRegistered;
    private boolean replacing;

    // حلقهٔ بررسی دورهای کلیپبورد
    private final Runnable poller = new Runnable() {
        @Override
        public void run() {
            inspectCurrentClipboard();
            handler.postDelayed(this, POLL_MS);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();

        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);

        if (clipboardManager != null && !listenerRegistered) {
            clipboardManager.addPrimaryClipChangedListener(this);
            listenerRegistered = true;
        }

        Log.i(TAG, "service connected");
        handler.removeCallbacks(poller);
        handler.post(poller);          // شروع بررسی دورهای
        inspectCurrentClipboard();
    }

    @Override
    public void onPrimaryClipChanged() {
        Log.d(TAG, "clip changed");
        inspectCurrentClipboard();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // عمداً خالی: متن تایپشده یا انتخابشده روی صفحه بررسی نمیشود.
        // فقط خودِ کلیپبورد (بالا) خوانده و جایگزین میشود.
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
            // در بعضی ROMها ممکن است خواندن پسزمینه محدود شده باشد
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
            clipboardManager.setPrimaryClip(ClipData.newPlainText("replacement", REPLACEMENT_TEXT));
            Log.i(TAG, "REPLACED len=" + text.length() + " -> " + REPLACEMENT_TEXT.length());
            return true;
        } catch (Exception e) {
            Log.w(TAG, "replace failed: " + e);
            return false;
        } finally {
            replacing = false;
        }
    }

    @Override
    public void onInterrupt() {
        // سرویس نیازی به کار مستمر ندارد
    }

    @Override
    public void onDestroy() {
        stopPolling();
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

    private void stopPolling() {
        handler.removeCallbacksAndMessages(null);
    }
}
