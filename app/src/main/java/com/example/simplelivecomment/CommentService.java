package com.example.simplelivecomment;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class CommentService extends AccessibilityService {
    private static CommentService instance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private volatile boolean running = false;
    private volatile boolean stopRequested = false;
    private volatile int sentCount = 0;
    private volatile String lastStatus = "جاهز";
    private volatile boolean tiktokInForeground = false;

    private Thread worker;
    private int cursor = 0;

    private WindowManager windowManager;
    private View bubbleView;
    private View panelView;
    private WindowManager.LayoutParams bubbleParams;
    private WindowManager.LayoutParams panelParams;

    private TextView tvPanelStatus;
    private TextView tvPanelCount;

    private final Runnable overlayRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            updateOverlayUi();
            handler.postDelayed(this, 600);
        }
    };

    public static CommentService getInstance() {
        return instance;
    }

    public boolean isRunning() {
        return running;
    }

    public int getSentCount() {
        return sentCount;
    }

    public String getLastStatus() {
        return lastStatus;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        lastStatus = "الخدمة متصلة وجاهزة";
        Config.saveRunning(this, false);
        refreshTikTokForegroundState();
        syncOverlayVisibility();
        handler.removeCallbacks(overlayRefreshRunnable);
        handler.post(overlayRefreshRunnable);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
            return;
        }
        int type = event.getEventType();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            type == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            CharSequence pkg = event.getPackageName();
            if (pkg != null) {
                String p = pkg.toString();
                if (Config.TIKTOK_PKG_MAIN.equals(p) || Config.TIKTOK_PKG_ALT.equals(p)) {
                    tiktokInForeground = true;
                } else if (!p.equals(getPackageName()) && !p.startsWith("com.android.systemui")) {
                    refreshTikTokForegroundState();
                }
            } else {
                refreshTikTokForegroundState();
            }
            handler.post(this::syncOverlayVisibility);
        }
    }

    @Override
    public void onInterrupt() {
        lastStatus = "تمت مقاطعة الخدمة";
    }

    @Override
    public void onDestroy() {
        stopLoop();
        handler.removeCallbacks(overlayRefreshRunnable);
        removeOverlays();
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }

    public boolean canDrawOverlaysSafe() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
    }

    public void syncOverlayVisibility() {
        if (!canDrawOverlaysSafe() || windowManager == null) {
            return;
        }
        if (tiktokInForeground) {
            ensureBubbleCreated();
            if (bubbleView != null && bubbleView.getVisibility() != View.VISIBLE) {
                bubbleView.setVisibility(View.VISIBLE);
            }
        } else {
            hidePanel();
            if (bubbleView != null && bubbleView.getVisibility() != View.GONE) {
                bubbleView.setVisibility(View.GONE);
            }
        }
    }

    private int getOverlayWindowType() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        return WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void ensureBubbleCreated() {
        if (bubbleView != null || windowManager == null) {
            return;
        }
        TextView bubble = new TextView(this);
        bubble.setText("💬");
        bubble.setTextSize(22f);
        bubble.setGravity(Gravity.CENTER);
        int size = dp(52);
        bubble.setLayoutParams(new ViewGroup.LayoutParams(size, size));

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#111827"));
        bg.setStroke(dp(2), Color.parseColor("#10B981"));
        bubble.setBackground(bg);
        bubble.setElevation(dp(8));

        bubbleParams = new WindowManager.LayoutParams(
            size,
            size,
            getOverlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        );
        bubbleParams.gravity = Gravity.TOP | Gravity.END;
        bubbleParams.x = dp(12);
        bubbleParams.y = dp(220);

        bubble.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = bubbleParams.x;
                        initialY = bubbleParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (initialTouchX - event.getRawX());
                        int dy = (int) (event.getRawY() - initialTouchY);
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) {
                            moved = true;
                        }
                        bubbleParams.x = Math.max(0, initialX + dx);
                        bubbleParams.y = Math.max(0, initialY + dy);
                        try {
                            windowManager.updateViewLayout(bubbleView, bubbleParams);
                        } catch (Throwable ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            togglePanel();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });

        try {
            windowManager.addView(bubble, bubbleParams);
            bubbleView = bubble;
        } catch (Throwable ignored) {
            bubbleView = null;
        }
    }

    public void togglePanel() {
        if (panelView != null) {
            hidePanel();
        } else {
            showPanel();
        }
    }

    public void showPanel() {
        if (!canDrawOverlaysSafe() || windowManager == null) {
            return;
        }
        if (panelView != null) {
            updateOverlayUi();
            return;
        }

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(14), dp(14), dp(14), dp(14));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#FFFFFF"));
        cardBg.setCornerRadius(dp(16));
        cardBg.setStroke(dp(1), Color.parseColor("#CBD5E1"));
        container.setBackground(cardBg);
        container.setElevation(dp(12));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("أدوات التعليق التلقائي");
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.parseColor("#0F172A"));
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(tvTitle);

        Button btnClose = new Button(this);
        btnClose.setText("إغلاق");
        btnClose.setTextSize(12f);
        btnClose.setTextColor(Color.parseColor("#334155"));
        btnClose.setAllCaps(false);
        btnClose.setMinHeight(0);
        btnClose.setMinimumHeight(0);
        btnClose.setPadding(dp(10), dp(4), dp(10), dp(4));
        btnClose.setOnClickListener(v -> hidePanel());
        header.addView(btnClose);
        container.addView(header);

        tvPanelStatus = new TextView(this);
        tvPanelStatus.setTextSize(12f);
        tvPanelStatus.setTextColor(Color.parseColor("#334155"));
        tvPanelStatus.setPadding(0, dp(8), 0, dp(2));
        container.addView(tvPanelStatus);

        tvPanelCount = new TextView(this);
        tvPanelCount.setTextSize(13f);
        tvPanelCount.setTypeface(null, Typeface.BOLD);
        tvPanelCount.setTextColor(Color.parseColor("#059669"));
        tvPanelCount.setPadding(0, 0, 0, dp(8));
        container.addView(tvPanelCount);

        TextView lblComments = new TextView(this);
        lblComments.setText("التعليقات (كل سطر تعليق):");
        lblComments.setTextSize(12f);
        lblComments.setTypeface(null, Typeface.BOLD);
        lblComments.setTextColor(Color.parseColor("#1E293B"));
        container.addView(lblComments);

        EditText etComments = new EditText(this);
        etComments.setText(Config.getCommentsRaw(this));
        etComments.setTextSize(13f);
        etComments.setTextColor(Color.parseColor("#0F172A"));
        etComments.setMinLines(3);
        etComments.setMaxLines(5);
        etComments.setGravity(Gravity.TOP | Gravity.START);
        etComments.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etComments.setPadding(dp(10), dp(8), dp(10), dp(8));
        styleOverlayField(etComments);
        container.addView(etComments);

        LinearLayout rowInputs = new LinearLayout(this);
        rowInputs.setOrientation(LinearLayout.HORIZONTAL);
        rowInputs.setPadding(0, dp(8), 0, dp(6));

        LinearLayout colInterval = new LinearLayout(this);
        colInterval.setOrientation(LinearLayout.VERTICAL);
        colInterval.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView lblInt = new TextView(this);
        lblInt.setText("الفاصل (ثانية)");
        lblInt.setTextSize(11f);
        lblInt.setTextColor(Color.parseColor("#475569"));
        colInterval.addView(lblInt);

        EditText etInterval = new EditText(this);
        etInterval.setText(String.valueOf(Config.getIntervalSeconds(this)));
        etInterval.setTextSize(13f);
        etInterval.setInputType(InputType.TYPE_CLASS_NUMBER);
        etInterval.setPadding(dp(8), dp(6), dp(8), dp(6));
        styleOverlayField(etInterval);
        colInterval.addView(etInterval);
        rowInputs.addView(colInterval);

        View gap = new View(this);
        gap.setLayoutParams(new LinearLayout.LayoutParams(dp(8), 1));
        rowInputs.addView(gap);

        LinearLayout colRepeat = new LinearLayout(this);
        colRepeat.setOrientation(LinearLayout.VERTICAL);
        colRepeat.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView lblRep = new TextView(this);
        lblRep.setText("العدد (0=مستمر)");
        lblRep.setTextSize(11f);
        lblRep.setTextColor(Color.parseColor("#475569"));
        colRepeat.addView(lblRep);

        EditText etRepeat = new EditText(this);
        etRepeat.setText(String.valueOf(Config.getRepeatCount(this)));
        etRepeat.setTextSize(13f);
        etRepeat.setInputType(InputType.TYPE_CLASS_NUMBER);
        etRepeat.setPadding(dp(8), dp(6), dp(8), dp(6));
        styleOverlayField(etRepeat);
        colRepeat.addView(etRepeat);
        rowInputs.addView(colRepeat);

        container.addView(rowInputs);

        CheckBox cbRandom = new CheckBox(this);
        cbRandom.setText("عشوائي من القائمة");
        cbRandom.setTextSize(12f);
        cbRandom.setTextColor(Color.parseColor("#1E293B"));
        cbRandom.setChecked(Config.isRandomOrder(this));
        container.addView(cbRandom);

        LinearLayout rowBtns = new LinearLayout(this);
        rowBtns.setOrientation(LinearLayout.HORIZONTAL);
        rowBtns.setPadding(0, dp(8), 0, 0);

        Button btnStart = new Button(this);
        btnStart.setText("تشغيل");
        btnStart.setTextSize(13f);
        btnStart.setTypeface(null, Typeface.BOLD);
        btnStart.setTextColor(Color.WHITE);
        btnStart.setAllCaps(false);
        GradientDrawable startBg = new GradientDrawable();
        startBg.setColor(Color.parseColor("#16A34A"));
        startBg.setCornerRadius(dp(10));
        btnStart.setBackground(startBg);
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        startLp.setMarginEnd(dp(6));
        btnStart.setLayoutParams(startLp);
        btnStart.setOnClickListener(v -> {
            String raw = etComments.getText() != null ? etComments.getText().toString() : "";
            Config.saveCommentsRaw(this, raw);
            if (Config.getComments(this).isEmpty()) {
                Toast.makeText(getApplicationContext(), "اكتب تعليقًا أولًا", Toast.LENGTH_SHORT).show();
                return;
            }
            int sec = 5;
            try {
                sec = Math.max(1, Integer.parseInt(etInterval.getText().toString().trim()));
            } catch (Exception ignored) {
            }
            int rep = 0;
            try {
                rep = Math.max(0, Integer.parseInt(etRepeat.getText().toString().trim()));
            } catch (Exception ignored) {
            }
            Config.saveIntervalSeconds(this, sec);
            Config.saveRepeatCount(this, rep);
            Config.saveRandomOrder(this, cbRandom.isChecked());
            startLoop();
            updateOverlayUi();
            hidePanel();
            Toast.makeText(getApplicationContext(), "بدأ الإرسال التلقائي", Toast.LENGTH_SHORT).show();
        });
        rowBtns.addView(btnStart);

        Button btnStop = new Button(this);
        btnStop.setText("إيقاف");
        btnStop.setTextSize(13f);
        btnStop.setTypeface(null, Typeface.BOLD);
        btnStop.setTextColor(Color.WHITE);
        btnStop.setAllCaps(false);
        GradientDrawable stopBg = new GradientDrawable();
        stopBg.setColor(Color.parseColor("#DC2626"));
        stopBg.setCornerRadius(dp(10));
        btnStop.setBackground(stopBg);
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        stopLp.setMarginStart(dp(6));
        btnStop.setLayoutParams(stopLp);
        btnStop.setOnClickListener(v -> {
            stopLoop();
            updateOverlayUi();
            Toast.makeText(getApplicationContext(), "تم إيقاف الإرسال", Toast.LENGTH_SHORT).show();
        });
        rowBtns.addView(btnStop);

        container.addView(rowBtns);

        int width = Math.min(dp(320), getResources().getDisplayMetrics().widthPixels - dp(32));
        panelParams = new WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            getOverlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL |
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.CENTER;

        try {
            windowManager.addView(container, panelParams);
            panelView = container;
            updateOverlayUi();
        } catch (Throwable ignored) {
            panelView = null;
        }
    }

    private void styleOverlayField(EditText field) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F8FAFC"));
        bg.setCornerRadius(dp(8));
        bg.setStroke(dp(1), Color.parseColor("#CBD5E1"));
        field.setBackground(bg);
    }

    public void hidePanel() {
        if (panelView != null && windowManager != null) {
            try {
                windowManager.removeView(panelView);
            } catch (Throwable ignored) {
            }
            panelView = null;
            tvPanelStatus = null;
            tvPanelCount = null;
        }
    }

    private void removeOverlays() {
        hidePanel();
        if (bubbleView != null && windowManager != null) {
            try {
                windowManager.removeView(bubbleView);
            } catch (Throwable ignored) {
            }
            bubbleView = null;
        }
    }

    private void updateOverlayUi() {
        if (tvPanelStatus != null) {
            String stateLabel = running ? "يعمل" : "متوقف";
            tvPanelStatus.setText("الحالة (" + stateLabel + "): " + lastStatus);
        }
        if (tvPanelCount != null) {
            tvPanelCount.setText("تم إرسال: " + sentCount + " تعليق");
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    public synchronized void startLoop() {
        stopRequested = false;
        if (running && worker != null && worker.isAlive()) {
            return;
        }
        List<String> comments = Config.getComments(this);
        if (comments.isEmpty()) {
            lastStatus = "لا توجد تعليقات محفوظة";
            running = false;
            Config.saveRunning(this, false);
            return;
        }
        running = true;
        sentCount = 0;
        cursor = 0;
        lastStatus = "جاري البدء...";
        Config.saveRunning(this, true);

        worker = new Thread(() -> {
            try {
                runLoop();
            } catch (Throwable t) {
                if (!stopRequested) {
                    String msg = t.getMessage();
                    lastStatus = "تنبيه: " + t.getClass().getSimpleName() + (msg != null ? (" - " + msg) : "");
                }
            } finally {
                running = false;
                Config.saveRunning(this, false);
                worker = null;
            }
        });
        worker.setDaemon(true);
        worker.start();
    }

    public synchronized void stopLoop() {
        stopRequested = true;
        running = false;
        Config.saveRunning(this, false);
        if (worker != null) {
            worker.interrupt();
        }
        lastStatus = "متوقف";
    }

    private void runLoop() {
        while (!stopRequested && running) {
            List<String> comments = Config.getComments(this);
            if (comments.isEmpty()) {
                lastStatus = "قائمة التعليقات فارغة";
                break;
            }

            int repeatCount = Config.getRepeatCount(this);
            if (repeatCount > 0 && sentCount >= repeatCount) {
                lastStatus = "اكتمل العدد المطلوب (" + repeatCount + ")";
                break;
            }

            try {
                if (!isTikTokForeground()) {
                    tiktokInForeground = false;
                    handler.post(this::syncOverlayVisibility);
                    lastStatus = "في انتظار فتح تيك توك...";
                    sleepSafe(1200);
                    continue;
                }

                tiktokInForeground = true;
                String text = pickComment(comments);
                if (text == null || text.trim().isEmpty()) {
                    sleepSafe(500);
                    continue;
                }

                lastStatus = "جاري إرسال: " + text;
                boolean ok = sendSingleComment(text);
                if (ok) {
                    sentCount++;
                    lastStatus = "تم إرسال تعليق #" + sentCount;
                } else {
                    lastStatus = "لم يتم العثور على خانة أو زر الإرسال، إعادة المحاولة...";
                }

                if (repeatCount > 0 && sentCount >= repeatCount) {
                    lastStatus = "اكتمل العدد المطلوب (" + repeatCount + ")";
                    break;
                }

                long intervalMs = Math.max(1L, Config.getIntervalSeconds(this)) * 1000L;
                sleepSafe(intervalMs);
            } catch (Throwable stepErr) {
                if (stopRequested || !running) {
                    break;
                }
                String m = stepErr.getMessage();
                lastStatus = "إعادة محاولة بعد خطأ: " + (m != null && !m.isEmpty() ? m : stepErr.getClass().getSimpleName());
                sleepSafe(1500);
            }
        }
        if (stopRequested) {
            lastStatus = "متوقف";
        }
    }

    private String pickComment(List<String> comments) {
        if (Config.isRandomOrder(this)) {
            return comments.get(random.nextInt(comments.size()));
        }
        String item = comments.get(cursor % comments.size());
        cursor++;
        return item;
    }

    private void refreshTikTokForegroundState() {
        tiktokInForeground = isTikTokForeground();
    }

    private boolean isTikTokForeground() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) {
                return false;
            }
            CharSequence pkg = root.getPackageName();
            String pkgName = pkg != null ? pkg.toString() : "";
            root.recycle();
            return Config.TIKTOK_PKG_MAIN.equals(pkgName) || Config.TIKTOK_PKG_ALT.equals(pkgName);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean sendSingleComment(String text) {
        AccessibilityNodeInfo root = null;
        AccessibilityNodeInfo input = null;
        try {
            root = getRootInActiveWindow();
            if (root == null) {
                return false;
            }

            input = findCommentInput(root);
            if (input == null) {
                return false;
            }

            input.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            input.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            sleepSafe(200);

            boolean typed = setTextIntoNode(input, text);
            if (!typed) {
                typed = pasteIntoNode(input, text);
            }
            if (!typed) {
                return false;
            }

            sleepSafe(250);

            AccessibilityNodeInfo freshRoot = getRootInActiveWindow();
            AccessibilityNodeInfo sendBtn = freshRoot != null ? findSendButton(freshRoot) : null;
            if (sendBtn != null) {
                boolean clicked = sendBtn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                sendBtn.recycle();
                if (freshRoot != null) {
                    freshRoot.recycle();
                }
                if (clicked) {
                    return true;
                }
            } else if (freshRoot != null) {
                freshRoot.recycle();
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return input.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
            }
            return false;
        } finally {
            if (input != null) {
                try {
                    input.recycle();
                } catch (Throwable ignored) {
                }
            }
            if (root != null) {
                try {
                    root.recycle();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private boolean setTextIntoNode(AccessibilityNodeInfo node, String text) {
        try {
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
            return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean pasteIntoNode(AccessibilityNodeInfo node, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                ClipData clip = ClipData.newPlainText("comment", text);
                cm.setPrimaryClip(clip);
            }
            return node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private AccessibilityNodeInfo findCommentInput(AccessibilityNodeInfo root) {
        String[] knownIds = {
            Config.TIKTOK_PKG_MAIN + ":id/hcj",
            Config.TIKTOK_PKG_MAIN + ":id/hcm",
            Config.TIKTOK_PKG_MAIN + ":id/isx",
            Config.TIKTOK_PKG_ALT + ":id/hcj",
            Config.TIKTOK_PKG_ALT + ":id/hcm",
            Config.TIKTOK_PKG_ALT + ":id/isx"
        };
        for (String id : knownIds) {
            List<AccessibilityNodeInfo> found = safeFindByViewId(root, id);
            for (AccessibilityNodeInfo n : found) {
                if (n != null && n.isEditable()) {
                    return n;
                }
            }
        }
        return findEditableRecursive(root);
    }

    private AccessibilityNodeInfo findSendButton(AccessibilityNodeInfo root) {
        String[] knownIds = {
            Config.TIKTOK_PKG_MAIN + ":id/jl7",
            Config.TIKTOK_PKG_MAIN + ":id/jl_",
            Config.TIKTOK_PKG_ALT + ":id/jl7",
            Config.TIKTOK_PKG_ALT + ":id/jl_"
        };
        for (String id : knownIds) {
            List<AccessibilityNodeInfo> found = safeFindByViewId(root, id);
            for (AccessibilityNodeInfo n : found) {
                if (n != null && n.isClickable() && n.isEnabled()) {
                    return n;
                }
            }
        }
        return findSendRecursive(root);
    }

    private List<AccessibilityNodeInfo> safeFindByViewId(AccessibilityNodeInfo root, String id) {
        try {
            List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByViewId(id);
            return list != null ? list : new ArrayList<>();
        } catch (Throwable ignored) {
            return new ArrayList<>();
        }
    }

    private AccessibilityNodeInfo findEditableRecursive(AccessibilityNodeInfo node) {
        if (node == null) {
            return null;
        }
        if (node.isEditable() && node.isEnabled()) {
            return node;
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                AccessibilityNodeInfo match = findEditableRecursive(child);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private AccessibilityNodeInfo findSendRecursive(AccessibilityNodeInfo node) {
        if (node == null) {
            return null;
        }
        CharSequence desc = node.getContentDescription();
        CharSequence txt = node.getText();
        String combined = ((desc != null ? desc.toString() : "") + " " + (txt != null ? txt.toString() : "")).toLowerCase();
        if (node.isClickable() && node.isEnabled() &&
            (combined.contains("send") || combined.contains("post") || combined.contains("إرسال") || combined.contains("نشر"))) {
            return node;
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                AccessibilityNodeInfo match = findSendRecursive(child);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private void sleepSafe(long ms) {
        long end = System.currentTimeMillis() + Math.max(0L, ms);
        while (!stopRequested && running && System.currentTimeMillis() < end) {
            try {
                Thread.sleep(Math.min(250L, end - System.currentTimeMillis()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    public void openOverlayPermissionScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
                );
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } catch (Exception ignored) {
            }
        }
    }
}
