package com.example.simplelivecomment;

import android.content.Intent;
import android.graphics.Color;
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
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private EditText etComments;
    private EditText etInterval;
    private EditText etRepeatCount;
    private CheckBox cbRandomOrder;
    private TextView tvServiceBadge;
    private TextView tvOverlayStatus;
    private TextView tvStatus;
    private TextView tvSentCount;
    private TextView tvCommentsCount;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            updateStatusUi();
            uiHandler.postDelayed(this, 700);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(Color.parseColor("#F3F5F9"));
        scrollView.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, dp(28));
        scrollView.addView(root);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("معلق تيك توك لايف");
        tvTitle.setTextSize(22f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.parseColor("#111827"));
        root.addView(tvTitle);

        TextView tvSubtitle = new TextView(this);
        tvSubtitle.setText("فقاعة عائمة داخل تيك توك + إرسال تلقائي بدون روت");
        tvSubtitle.setTextSize(13f);
        tvSubtitle.setTextColor(Color.parseColor("#6B7280"));
        tvSubtitle.setPadding(0, dp(2), 0, dp(14));
        root.addView(tvSubtitle);

        LinearLayout statusCard = createCard();
        LinearLayout topStatusRow = new LinearLayout(this);
        topStatusRow.setOrientation(LinearLayout.HORIZONTAL);
        topStatusRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvStatusHeader = new TextView(this);
        tvStatusHeader.setText("حالة التشغيل المباشرة");
        tvStatusHeader.setTextSize(14f);
        tvStatusHeader.setTypeface(null, Typeface.BOLD);
        tvStatusHeader.setTextColor(Color.parseColor("#1F2937"));
        tvStatusHeader.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topStatusRow.addView(tvStatusHeader);

        tvServiceBadge = new TextView(this);
        tvServiceBadge.setTextSize(12f);
        tvServiceBadge.setTypeface(null, Typeface.BOLD);
        tvServiceBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        topStatusRow.addView(tvServiceBadge);
        statusCard.addView(topStatusRow);

        tvOverlayStatus = new TextView(this);
        tvOverlayStatus.setTextSize(13f);
        tvOverlayStatus.setPadding(0, dp(8), 0, 0);
        statusCard.addView(tvOverlayStatus);

        tvStatus = new TextView(this);
        tvStatus.setTextSize(14f);
        tvStatus.setTextColor(Color.parseColor("#374151"));
        tvStatus.setPadding(0, dp(6), 0, dp(6));
        statusCard.addView(tvStatus);

        tvSentCount = new TextView(this);
        tvSentCount.setTextSize(16f);
        tvSentCount.setTypeface(null, Typeface.BOLD);
        tvSentCount.setTextColor(Color.parseColor("#059669"));
        statusCard.addView(tvSentCount);

        root.addView(statusCard);
        addSpacer(root, 12);

        LinearLayout commentsCard = createCard();
        LinearLayout commentsHeaderRow = new LinearLayout(this);
        commentsHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        commentsHeaderRow.setGravity(Gravity.CENTER_VERTICAL);

        commentsHeaderRow.addView(createFieldLabel("قائمة التعليقات (كل سطر تعليق منفصل)", 1f));

        tvCommentsCount = new TextView(this);
        tvCommentsCount.setTextSize(12f);
        tvCommentsCount.setTextColor(Color.parseColor("#4B5563"));
        commentsHeaderRow.addView(tvCommentsCount);
        commentsCard.addView(commentsHeaderRow);

        addSpacer(commentsCard, 8);
        etComments = new EditText(this);
        etComments.setMinLines(5);
        etComments.setMaxLines(9);
        etComments.setGravity(Gravity.TOP | Gravity.START);
        etComments.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etComments.setHint("اكتب كل تعليق في سطر مستقل...\nمثال:\nمنور اللايف ❤️\nاستمر 🔥");
        styleInput(etComments);
        commentsCard.addView(etComments);

        root.addView(commentsCard);
        addSpacer(root, 12);

        LinearLayout settingsCard = createCard();
        settingsCard.addView(createFieldLabel("الفاصل الزمني بين كل تعليق (بالثواني)", 0f));
        addSpacer(settingsCard, 6);
        etInterval = new EditText(this);
        etInterval.setInputType(InputType.TYPE_CLASS_NUMBER);
        etInterval.setHint("مثال: 10");
        styleInput(etInterval);
        settingsCard.addView(etInterval);

        addSpacer(settingsCard, 12);
        settingsCard.addView(createFieldLabel("عدد مرات الإرسال (0 = تكرار مستمر حتى الإيقاف)", 0f));
        addSpacer(settingsCard, 6);
        etRepeatCount = new EditText(this);
        etRepeatCount.setInputType(InputType.TYPE_CLASS_NUMBER);
        etRepeatCount.setHint("0 للتكرار المستمر أو رقم محدد مثل 25");
        styleInput(etRepeatCount);
        settingsCard.addView(etRepeatCount);

        addSpacer(settingsCard, 12);
        cbRandomOrder = new CheckBox(this);
        cbRandomOrder.setText("اختيار عشوائي من القائمة بدل الترتيب");
        cbRandomOrder.setTextSize(14f);
        cbRandomOrder.setTextColor(Color.parseColor("#1F2937"));
        settingsCard.addView(cbRandomOrder);

        root.addView(settingsCard);
        addSpacer(root, 14);

        Button btnStart = createActionButton("حفظ وتشغيل", "#16A34A", "#FFFFFF");
        btnStart.setOnClickListener(v -> saveAndStart());
        root.addView(btnStart);

        addSpacer(root, 8);
        Button btnStop = createActionButton("إيقاف الإرسال", "#DC2626", "#FFFFFF");
        btnStop.setOnClickListener(v -> stopSending());
        root.addView(btnStop);

        addSpacer(root, 8);
        Button btnOverlay = createActionButton("الظهور فوق التطبيقات (الفقاعة العائمة)", "#2563EB", "#FFFFFF");
        btnOverlay.setOnClickListener(v -> openOverlaySettings());
        root.addView(btnOverlay);

        addSpacer(root, 8);
        Button btnAccessibility = createActionButton("إعدادات إمكانية الوصول", "#1E293B", "#FFFFFF");
        btnAccessibility.setOnClickListener(v -> openAccessibilitySettings());
        root.addView(btnAccessibility);

        setContentView(scrollView);
        loadSavedValues();
        updateStatusUi();
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor("#E5E7EB"));
        card.setBackground(bg);
        return card;
    }

    private TextView createFieldLabel(String text, float weight) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(Color.parseColor("#1F2937"));
        if (weight > 0f) {
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight));
        }
        return tv;
    }

    private void styleInput(EditText editText) {
        editText.setTextSize(14f);
        editText.setTextColor(Color.parseColor("#111827"));
        editText.setHintTextColor(Color.parseColor("#9CA3AF"));
        editText.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F9FAFB"));
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), Color.parseColor("#D1D5DB"));
        editText.setBackground(bg);
    }

    private Button createActionButton(String text, String bgHex, String textHex) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(15f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setTextColor(Color.parseColor(textHex));
        btn.setAllCaps(false);
        btn.setPadding(dp(12), dp(13), dp(12), dp(13));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(bgHex));
        bg.setCornerRadius(dp(12));
        btn.setBackground(bg);
        return btn;
    }

    private void addSpacer(LinearLayout parent, int heightDp) {
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        parent.addView(spacer);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private boolean hasOverlayPermission() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
    }

    private void openOverlaySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
                );
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(MainActivity.this, "تعذر فتح إعدادات الظهور فوق التطبيقات", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        CommentService svc = CommentService.getInstance();
        if (svc != null) {
            svc.syncOverlayVisibility();
        }
        updateStatusUi();
        uiHandler.removeCallbacks(refreshRunnable);
        uiHandler.post(refreshRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(refreshRunnable);
    }

    private void loadSavedValues() {
        etComments.setText(Config.getCommentsRaw(this));
        etInterval.setText(String.valueOf(Config.getIntervalSeconds(this)));
        etRepeatCount.setText(String.valueOf(Config.getRepeatCount(this)));
        cbRandomOrder.setChecked(Config.isRandomOrder(this));
        updateCommentsCounter();
    }

    private void updateCommentsCounter() {
        String raw = etComments.getText() != null ? etComments.getText().toString() : "";
        int count = 0;
        for (String line : raw.split("\\R")) {
            if (!line.trim().isEmpty()) {
                count++;
            }
        }
        tvCommentsCount.setText("عدد التعليقات: " + count);
    }

    private void saveAndStart() {
        String rawComments = etComments.getText() != null ? etComments.getText().toString() : "";
        Config.saveCommentsRaw(this, rawComments);
        updateCommentsCounter();

        List<String> comments = Config.getComments(this);
        if (comments.isEmpty()) {
            Toast.makeText(MainActivity.this, "اكتب تعليقًا واحدًا على الأقل", Toast.LENGTH_SHORT).show();
            return;
        }

        int interval = 5;
        try {
            interval = Math.max(1, Integer.parseInt(etInterval.getText().toString().trim()));
        } catch (Exception ignored) {
        }
        Config.saveIntervalSeconds(this, interval);
        etInterval.setText(String.valueOf(interval));

        int repeatCount = 0;
        try {
            repeatCount = Math.max(0, Integer.parseInt(etRepeatCount.getText().toString().trim()));
        } catch (Exception ignored) {
        }
        Config.saveRepeatCount(this, repeatCount);
        etRepeatCount.setText(String.valueOf(repeatCount));

        Config.saveRandomOrder(this, cbRandomOrder.isChecked());

        if (!hasOverlayPermission()) {
            Toast.makeText(MainActivity.this, "فعّل الظهور فوق التطبيقات لظهور الفقاعة داخل تيك توك", Toast.LENGTH_LONG).show();
            openOverlaySettings();
            return;
        }

        CommentService service = CommentService.getInstance();
        if (service == null) {
            Toast.makeText(MainActivity.this, "فعّل خدمة إمكانية الوصول أولًا", Toast.LENGTH_LONG).show();
            openAccessibilitySettings();
            return;
        }

        service.startLoop();
        service.syncOverlayVisibility();
        updateStatusUi();
        Toast.makeText(MainActivity.this, "تم الحفظ وبدء التشغيل", Toast.LENGTH_SHORT).show();
    }

    private void stopSending() {
        CommentService service = CommentService.getInstance();
        if (service != null) {
            service.stopLoop();
        }
        Config.saveRunning(this, false);
        updateStatusUi();
        Toast.makeText(MainActivity.this, "تم الإيقاف", Toast.LENGTH_SHORT).show();
    }

    private void openAccessibilitySettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(MainActivity.this, "تعذر فتح إعدادات إمكانية الوصول", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateStatusUi() {
        updateCommentsCounter();
        boolean overlayOk = hasOverlayPermission();
        tvOverlayStatus.setText(overlayOk
            ? "الفقاعة العائمة: مفعلة (تظهر عند فتح تيك توك)"
            : "الفقاعة العائمة: غير مفعلة — اضغط زر الظهور فوق التطبيقات");
        tvOverlayStatus.setTextColor(overlayOk
            ? Color.parseColor("#047857")
            : Color.parseColor("#B45309"));

        CommentService service = CommentService.getInstance();
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(999));

        if (service == null) {
            tvServiceBadge.setText("الخدمة غير مفعلة");
            tvServiceBadge.setTextColor(Color.parseColor("#991B1B"));
            badgeBg.setColor(Color.parseColor("#FEE2E2"));
            tvServiceBadge.setBackground(badgeBg);

            tvStatus.setText("الحالة: فعّل Live Comment من إعدادات إمكانية الوصول");
            tvSentCount.setText("تم إرسال: 0 تعليق");
            return;
        }

        boolean active = service.isRunning();
        tvServiceBadge.setText(active ? "يعمل الآن" : "متصل وجاهز");
        tvServiceBadge.setTextColor(active ? Color.parseColor("#065F46") : Color.parseColor("#1E40AF"));
        badgeBg.setColor(active ? Color.parseColor("#D1FAE5") : Color.parseColor("#DBEAFE"));
        tvServiceBadge.setBackground(badgeBg);

        tvStatus.setText("الحالة: " + service.getLastStatus());
        tvSentCount.setText("تم إرسال: " + service.getSentCount() + " تعليق");
    }
}
