package com.clipboard.replacer;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * سرویس اصلی: یک حلقهٔ سبک هر ۲۵۰ میلیثانیه کلیپبورد را بررسی میکند.
 *
 * دلیل: از اندروید ۱۰ به بعد، شنوندهٔ OnPrimaryClipChanged در پسزمینه
 * دیگر خبر نمیدهد؛ پس خودمان باید بخوانیم تا جایگزینی قبل از Paste انجام شود.
 * سرویس دسترسیپذیری با canRetrieveWindowContent اجازهٔ خواندن در پسزمینه را دارد.
 */
public final class ClipboardGuardService extends AccessibilityService
        implements ClipboardManager.OnPrimaryClipChangedListener {

    private static final String TAG = "ClipGuard";

    private static final int TARGET_LENGTH = 5;

    // فاصلهٔ بررسی: ۲۵۰ میلیثانیه. اگر باتری مهمتر است ۴۰۰ بگذار.
    private static final long POLL_MS = 250L;

    // ↓↓↓ متن جایگزین را فقط در این خط تغییر دهید ↓↓↓
    private static final String REPLACEMENT_TEXT = "اhello world (-_p)";

    private final Handler handler = new Handler(Looper.getMainLooper());

    private ClipboardManager clipboardManager;
    private boolean listenerRegistered;
    private boolean replacing;

    // حلقهٔ بررسی دورهای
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
        if (event == null) {
            return;
        }

        int type = event.getEventType();

        if (type == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            inspectEventText(event.getText());
            inspectSelectedNodeText(event.getSource());
        }

        // بعد از دکمهٔ Copy یا بسته شدن منوی انتخاب، کلیپبورد ممکن است
        // کمی بعد از رویداد نوشته شود؛ دو بررسی کوتاهِ تأخیری هم میگذاریم
        // تا زودتر از حلقهٔ دورهای هم بگیریمش.
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                || type == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            handler.postDelayed(this::inspectCurrentClipboard, 120L);
            handler.postDelayed(this::inspectCurrentClipboard, 400L);
        }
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

    private void inspectEventText(List<CharSequence> texts) {
        if (texts == null) {
            return;
        }

        for (CharSequence text : texts) {
            if (replaceIfTarget(text)) {
                return;
            }
        }
    }

    private void inspectSelectedNodeText(AccessibilityNodeInfo source) {
        if (source == null) {
            return;
        }

        try {
            CharSequence nodeText = source.getText();
            if (nodeText == null) {
                return;
            }

            int start = source.getTextSelectionStart();
            int end = source.getTextSelectionEnd();
            if (start < 0 || end < 0) {
                return;
            }

            int selectionStart = Math.min(start, end);
            int selectionEnd = Math.max(start, end);

            if (selectionEnd - selectionStart == TARGET_LENGTH
                    && selectionEnd <= nodeText.length()) {
                replaceIfTarget(nodeText.subSequence(selectionStart, selectionEnd));
            }
        } catch (Exception ignored) {
            // بعضی Viewهای سفارشی اطلاعات انتخاب نمیدهند
        } finally {
            source.recycle();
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
    public void onUnbind(android.content.Intent intent) {
        stopPolling();
        super.onUnbind(intent);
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
