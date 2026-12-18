package com.example.simplelivecomment;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class CommentService extends AccessibilityService {
    private static CommentService instance;
    private final Random random = new Random();

    private volatile boolean running = false;
    private volatile boolean stopRequested = false;
    private volatile int sentCount = 0;
    private volatile String lastStatus = "جاهز";

    private Thread worker;
    private int cursor = 0;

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
        lastStatus = "الخدمة متصلة وجاهزة";
        Config.saveRunning(this, false);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
        lastStatus = "تمت مقاطعة الخدمة";
    }

    @Override
    public void onDestroy() {
        stopLoop();
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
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
                    lastStatus = "في انتظار فتح تيك توك...";
                    sleepSafe(1200);
                    continue;
                }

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

    private AccessibilityNodeInfo getActiveRootSafe() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                return root;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && getWindows() != null) {
                for (AccessibilityWindowInfo win : getWindows()) {
                    if (win != null && win.isActive() && win.getRoot() != null) {
                        return win.getRoot();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private boolean isTikTokForeground() {
        try {
            AccessibilityNodeInfo root = getActiveRootSafe();
            if (root == null) {
                return false;
            }
            CharSequence pkg = root.getPackageName();
            String pkgName = pkg != null ? pkg.toString() : "";
            return Config.TIKTOK_PKG_MAIN.equals(pkgName) || Config.TIKTOK_PKG_ALT.equals(pkgName);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean sendSingleComment(String text) {
        try {
            AccessibilityNodeInfo root = getActiveRootSafe();
            if (root == null) {
                return false;
            }

            AccessibilityNodeInfo input = findCommentInput(root);
            if (input == null) {
                boolean opened = openLiveCommentBox(root);
                if (!opened) {
                    return false;
                }
                sleepSafe(450);
                AccessibilityNodeInfo openedRoot = getActiveRootSafe();
                input = openedRoot != null ? findCommentInput(openedRoot) : null;
                if (input == null) {
                    return false;
                }
            }

            input.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            input.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            sleepSafe(250);

            boolean typed = setTextIntoNode(input, text);
            if (!typed) {
                typed = pasteIntoNode(input, text);
            }
            if (!typed) {
                return false;
            }

            sleepSafe(300);

            AccessibilityNodeInfo freshRoot = getActiveRootSafe();
            AccessibilityNodeInfo sendBtn = freshRoot != null ? findSendButton(freshRoot) : null;
            if (sendBtn != null) {
                boolean clicked = sendBtn.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                if (clicked) {
                    return true;
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return input.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean openLiveCommentBox(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo trigger = findCommentTriggerRecursive(root);
        if (trigger == null) {
            return false;
        }
        if (trigger.isClickable() && trigger.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true;
        }
        AccessibilityNodeInfo parent = trigger.getParent();
        while (parent != null) {
            if (parent.isClickable() && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true;
            }
            parent = parent.getParent();
        }
        return false;
    }

    private AccessibilityNodeInfo findCommentTriggerRecursive(AccessibilityNodeInfo node) {
        if (node == null) {
            return null;
        }
        CharSequence txt = node.getText();
        CharSequence desc = node.getContentDescription();
        String combined = ((txt != null ? txt.toString() : "") + " " + (desc != null ? desc.toString() : "")).toLowerCase();
        if (combined.contains("type") || combined.contains("comment") || combined.contains("تعليق") || combined.contains("اكتب")) {
            if (!node.isEditable()) {
                return node;
            }
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                AccessibilityNodeInfo match = findCommentTriggerRecursive(child);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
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
                if (n != null && n.isClickable()) {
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
        if (node.isEditable()) {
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
        if (node.isClickable() &&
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
}
