package com.huanleshiguang.app;

import android.Manifest;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQUEST_VPN = 2107;
    private static final int REQUEST_NOTIFICATIONS = 2108;

    // Warm paper & persimmon palette — crafted domestic consumer utility aesthetic
    private static final int CANVAS = Color.rgb(246, 245, 241);       // #F6F5F1
    private static final int SURFACE = Color.WHITE;                   // #FFFFFF
    private static final int SURFACE_SUBTLE = Color.rgb(243, 241, 236); // #F3F1EC
    private static final int BORDER = Color.rgb(232, 228, 220);       // #E8E4DC
    private static final int DIVIDER = Color.rgb(240, 237, 231);      // #F0EDE7

    private static final int INK = Color.rgb(29, 28, 26);             // #1D1C1A
    private static final int INK_SECONDARY = Color.rgb(122, 118, 110);// #7A766E
    private static final int INK_TERTIARY = Color.rgb(166, 161, 152); // #A6A198

    private static final int ACCENT = Color.rgb(232, 93, 63);         // #E85D3F
    private static final int ACCENT_SOFT = Color.rgb(252, 238, 233);  // #FCEEE9
    private static final int ACCENT_DEEP = Color.rgb(204, 71, 43);    // #CC472B

    private static final int OK_GREEN = Color.rgb(27, 138, 90);       // #1B8A5A
    private static final int OK_SOFT = Color.rgb(232, 246, 239);      // #E8F6EF

    private static final int TRACK_OFF = Color.rgb(221, 217, 209);    // #DDD9D1

    private TextView statusBadge;
    private TextView statusTitle;
    private TextView statusDetail;
    private TextView statusButton;
    private TextView skippedValue;
    private TextView dnsBlockedValue;
    private TextView returnedValue;

    private PillSwitch autoSkipSwitch;
    private PillSwitch landscapeResumeSwitch;
    private PillSwitch landscapeFullscreenSwitch;
    private View landscapeFullscreenRow;
    private View landscapeFullscreenDivider;
    private PillSwitch closeRewardSwitch;
    private PillSwitch coverAdsSwitch;
    private PillSwitch autoReturnSwitch;

    private final Map<String, PillSwitch> targetSwitches = new LinkedHashMap<>();
    private final Map<String, TextView> targetSubtitles = new LinkedHashMap<>();
    private PillSwitch globalModeSwitch;

    private PillSwitch dnsFilterSwitch;
    private TextView dnsRowSubtitle;
    private EditText dnsRuleInput;
    private TextView dnsLearnRightText;

    private LinearLayout advancedContent;
    private TextView advancedArrow;
    private boolean advancedExpanded = false;
    private PillSwitch forceSkipSwitch;
    private PillSwitch observeOnlySwitch;
    private TextView diagBoxText;

    private boolean updating;
    private boolean resumed;
    private final Runnable targetRestartRunnable = this::restartDnsForTargets;
    private final Runnable liveRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (!resumed) {
                return;
            }
            refresh();
            if (statusTitle != null) {
                statusTitle.postDelayed(this, 1500);
            }
        }
    };

    private interface ToggleListener {
        void onChanged(boolean checked);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        refresh();
        if (statusTitle != null) {
            statusTitle.removeCallbacks(liveRefreshRunnable);
            statusTitle.postDelayed(liveRefreshRunnable, 1200);
        }
    }

    @Override
    protected void onPause() {
        resumed = false;
        if (statusTitle != null) {
            statusTitle.removeCallbacks(liveRefreshRunnable);
        }
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && statusTitle != null) {
            refresh();
        }
    }

    private void configureWindow() {
        getWindow().setStatusBarColor(CANVAS);
        getWindow().setNavigationBarColor(CANVAS);
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(CANVAS);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(34));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            view.setPadding(0, top, 0, bottom);
            return insets;
        });

        addTopBrandBar(root);
        addHeroStatusCard(root);
        addWatchingExperienceSection(root);
        addTargetAppsSection(root);
        addLocalFilterSection(root);
        addAdvancedSection(root);
        addFooter(root);

        setContentView(scroll);
        wireActions();
    }

    private void addTopBrandBar(LinearLayout root) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(6), dp(2), dp(16));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_launcher);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(dp(12), 0, 0, 0);

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView appTitle = label("欢乐时光", 22, INK, true);
        nameRow.addView(appTitle);

        TextView verTag = label("v1.2.1", 10.5f, INK_SECONDARY, true);
        verTag.setBackground(pillDrawable(BORDER));
        verTag.setPadding(dp(7), dp(2), dp(7), dp(2));
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.leftMargin = dp(8);
        nameRow.addView(verTag, verLp);

        titleCol.addView(nameRow);

        TextView sub = label("短剧看片助手 · 纯本地静默运行", 12, INK_SECONDARY, false);
        sub.setPadding(0, dp(2), 0, 0);
        titleCol.addView(sub);

        row.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row);
    }

    private void addHeroStatusCard(LinearLayout root) {
        LinearLayout card = surfaceCard();

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(18), dp(18), dp(16));

        statusBadge = label("", 11.5f, OK_GREEN, true);
        statusBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        body.addView(statusBadge, badgeLp);

        statusTitle = label("", 17.5f, INK, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(10);
        body.addView(statusTitle, titleLp);

        statusDetail = label("", 12.5f, INK_SECONDARY, false);
        statusDetail.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        detailLp.topMargin = dp(5);
        detailLp.bottomMargin = dp(14);
        body.addView(statusDetail, detailLp);

        statusButton = label("", 14, Color.WHITE, true);
        statusButton.setGravity(Gravity.CENTER);
        statusButton.setClickable(true);
        statusButton.setFocusable(true);
        body.addView(statusButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        card.addView(body);
        card.addView(fullDivider());

        // Compact 3-column inline statistics bar
        LinearLayout statsBar = new LinearLayout(this);
        statsBar.setOrientation(LinearLayout.HORIZONTAL);
        statsBar.setGravity(Gravity.CENTER_VERTICAL);
        statsBar.setPadding(dp(8), dp(12), dp(8), dp(12));

        statsBar.addView(statColumn("累计跳过", v -> skippedValue = v),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statsBar.addView(verticalDivider());
        statsBar.addView(statColumn("域名拦截", v -> dnsBlockedValue = v),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statsBar.addView(verticalDivider());
        statsBar.addView(statColumn("拦截误跳", v -> returnedValue = v),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(statsBar);
        addBlock(root, card, 0, 0);
    }

    private interface ValueHolder {
        void bind(TextView tv);
    }

    private LinearLayout statColumn(String caption, ValueHolder holder) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView num = label("0", 18, INK, true);
        num.setGravity(Gravity.CENTER);
        holder.bind(num);
        col.addView(num);
        TextView cap = label(caption, 11, INK_SECONDARY, false);
        cap.setGravity(Gravity.CENTER);
        cap.setPadding(0, dp(2), 0, 0);
        col.addView(cap);
        return col;
    }

    private void addWatchingExperienceSection(LinearLayout root) {
        addSectionHeader(root, "看剧体验");
        LinearLayout card = surfaceCard();

        autoSkipSwitch = addSwitchRow(card,
                "自动跳过广告",
                "点击跳过按钮，自动划走短剧插页广告",
                false);
        card.addView(insetDivider());

        landscapeResumeSwitch = addSwitchRow(card,
                "红果横屏连播",
                "横屏遇读秒广告自动切回竖屏、滑至下一集",
                false);

        landscapeFullscreenDivider = insetDivider();
        card.addView(landscapeFullscreenDivider);

        RowBundle fsBundle = createSwitchRow(
                "切集后自动全屏",
                "进入下一集后自动点击“全屏观看”恢复横屏",
                true);
        landscapeFullscreenRow = fsBundle.row;
        landscapeFullscreenSwitch = fsBundle.toggle;
        card.addView(landscapeFullscreenRow);

        card.addView(insetDivider());
        closeRewardSwitch = addSwitchRow(card,
                "清理悬浮领奖挂件",
                "自动点掉播放页红包、听读金币等悬浮图标",
                false);

        card.addView(insetDivider());
        coverAdsSwitch = addSwitchRow(card,
                "读秒期间黑幕遮挡",
                "遇到无法跳过的倒计时，用深色幕布遮住画面",
                false);

        card.addView(insetDivider());
        autoReturnSwitch = addSwitchRow(card,
                "拦截摇一摇误跳",
                "未触屏却被跳转至购物或外部应用时自动返回",
                false);

        addBlock(root, card, 0, 0);
    }

    private void addTargetAppsSection(LinearLayout root) {
        addSectionHeader(root, "生效应用");
        LinearLayout card = surfaceCard();

        String[] monograms = {"果", "漫", "番"};
        int[] badgeBgs = {
                Color.rgb(252, 238, 233),
                Color.rgb(253, 243, 230),
                Color.rgb(252, 235, 236)
        };
        int[] badgeFgs = {
                Color.rgb(217, 78, 48),
                Color.rgb(198, 112, 28),
                Color.rgb(204, 59, 61)
        };

        Map<String, Boolean> installed = TargetApps.installedMap(this);
        for (int i = 0; i < TargetApps.PACKAGES.length; i++) {
            if (i > 0) {
                card.addView(insetDivider(dp(64)));
            }
            String pkg = TargetApps.PACKAGES[i];
            boolean isInstalled = Boolean.TRUE.equals(installed.get(pkg));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(13), dp(16), dp(13));
            applyRowRipple(row);

            TextView avatar = label(monograms[i], 14.5f, badgeFgs[i], true);
            avatar.setGravity(Gravity.CENTER);
            avatar.setBackground(roundedFill(badgeBgs[i], 10));
            row.addView(avatar, new LinearLayout.LayoutParams(dp(36), dp(36)));

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setPadding(dp(12), 0, dp(12), 0);
            TextView name = label(TargetApps.LABELS[i], 15, INK, false);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            textCol.addView(name);

            TextView sub = label(isInstalled ? "已安装" : "手机未安装",
                    11.5f, isInstalled ? INK_SECONDARY : INK_TERTIARY, false);
            sub.setPadding(0, dp(2), 0, 0);
            textCol.addView(sub);
            targetSubtitles.put(pkg, sub);

            row.addView(textCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            PillSwitch toggle = new PillSwitch(this);
            toggle.setToggleEnabled(isInstalled);
            row.addView(toggle, new LinearLayout.LayoutParams(dp(46), dp(26)));

            if (isInstalled) {
                row.setOnClickListener(v -> toggle.performUserToggle());
            } else {
                row.setAlpha(0.62f);
            }
            targetSwitches.put(pkg, toggle);
            card.addView(row);
        }

        card.addView(fullDivider());
        globalModeSwitch = addSwitchRow(card,
                "其他应用开屏跳过",
                "刚打开非短剧应用时，顺带跳过明确的开屏广告",
                false);

        addBlock(root, card, 0, 0);
    }

    private void addLocalFilterSection(LinearLayout root) {
        addSectionHeader(root, "网络层过滤（可选）");
        LinearLayout card = surfaceCard();

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyRowRipple(topRow);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setPadding(0, 0, dp(14), 0);
        TextView title = label("本地广告域名拦截", 15, INK, false);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(title);

        dnsRowSubtitle = label("", 12, INK_SECONDARY, false);
        dnsRowSubtitle.setLineSpacing(dp(2), 1f);
        dnsRowSubtitle.setPadding(0, dp(3), 0, 0);
        textCol.addView(dnsRowSubtitle);

        topRow.addView(textCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        dnsFilterSwitch = new PillSwitch(this);
        topRow.addView(dnsFilterSwitch, new LinearLayout.LayoutParams(dp(46), dp(26)));
        topRow.setOnClickListener(v -> toggleDnsFilter());
        dnsFilterSwitch.setOnClickListener(v -> toggleDnsFilter());
        card.addView(topRow);

        card.addView(insetDivider());

        // Custom domain input bar
        LinearLayout inputWrap = new LinearLayout(this);
        inputWrap.setOrientation(LinearLayout.HORIZONTAL);
        inputWrap.setGravity(Gravity.CENTER_VERTICAL);
        inputWrap.setPadding(dp(16), dp(11), dp(16), dp(11));

        dnsRuleInput = new EditText(this);
        dnsRuleInput.setSingleLine(true);
        dnsRuleInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        dnsRuleInput.setTextColor(INK);
        dnsRuleInput.setHintTextColor(INK_TERTIARY);
        dnsRuleInput.setHint("添加屏蔽域名，如 ads.example.com");
        dnsRuleInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        dnsRuleInput.setBackground(roundedFill(SURFACE_SUBTLE, 10));
        dnsRuleInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        inputWrap.addView(dnsRuleInput, new LinearLayout.LayoutParams(
                0, dp(38), 1f));

        TextView addBtn = label("添加", 13, INK, true);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setBackground(roundedStrokeFill(SURFACE_SUBTLE, BORDER, 10));
        addBtn.setClickable(true);
        addBtn.setFocusable(true);
        addBtn.setOnClickListener(v -> addCustomDnsRule());
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(dp(58), dp(38));
        addLp.leftMargin = dp(8);
        inputWrap.addView(addBtn, addLp);

        card.addView(inputWrap);
        card.addView(insetDivider());

        // Learned domains link row
        LinearLayout learnRow = new LinearLayout(this);
        learnRow.setOrientation(LinearLayout.HORIZONTAL);
        learnRow.setGravity(Gravity.CENTER_VERTICAL);
        learnRow.setPadding(dp(16), dp(13), dp(16), dp(13));
        applyRowRipple(learnRow);
        learnRow.setOnClickListener(v -> showLearnedDomains());

        TextView learnTitle = label("自动学习的广告域名", 14, INK, false);
        learnRow.addView(learnTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        dnsLearnRightText = label("暂无记录 ›", 12.5f, INK_SECONDARY, false);
        learnRow.addView(dnsLearnRightText);
        card.addView(learnRow);

        addBlock(root, card, 0, 0);
    }

    private void addAdvancedSection(LinearLayout root) {
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(4), dp(22), dp(4), dp(8));
        headerRow.setClickable(true);
        headerRow.setFocusable(true);

        TextView title = label("高级选项与测试反馈", 13, INK_SECONDARY, true);
        headerRow.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        advancedArrow = label("展开 ▾", 12.5f, INK_SECONDARY, false);
        headerRow.addView(advancedArrow);

        advancedContent = surfaceCard();
        advancedContent.setVisibility(View.GONE);

        headerRow.setOnClickListener(v -> {
            advancedExpanded = !advancedExpanded;
            advancedContent.setVisibility(advancedExpanded ? View.VISIBLE : View.GONE);
            advancedArrow.setText(advancedExpanded ? "收起 ▴" : "展开 ▾");
            if (advancedExpanded) {
                refreshDiagnosticsBox();
            }
        });

        forceSkipSwitch = addSwitchRow(advancedContent,
                "选集模式跳广告（旧版）",
                "退出广告后从历史/选集页跳下一集，与横屏连播互斥",
                false);
        advancedContent.addView(insetDivider());

        observeOnlySwitch = addSwitchRow(advancedContent,
                "横屏连播仅观察（排障用）",
                "只记录状态机判定日志，不执行返回、上滑和点击",
                false);
        advancedContent.addView(fullDivider());

        LinearLayout diagWrap = new LinearLayout(this);
        diagWrap.setOrientation(LinearLayout.VERTICAL);
        diagWrap.setPadding(dp(16), dp(14), dp(16), dp(16));

        TextView diagLabel = label("运行状态与诊断摘要", 13, INK, true);
        diagWrap.addView(diagLabel);

        diagBoxText = label("暂无运行记录", 11.5f, INK_SECONDARY, false);
        diagBoxText.setTypeface(Typeface.MONOSPACE);
        diagBoxText.setLineSpacing(dp(2.5f), 1f);
        diagBoxText.setBackground(roundedFill(SURFACE_SUBTLE, 10));
        diagBoxText.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.topMargin = dp(8);
        boxLp.bottomMargin = dp(12);
        diagWrap.addView(diagBoxText, boxLp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView copyBtn = label("复制测试诊断日志", 13, Color.WHITE, true);
        copyBtn.setGravity(Gravity.CENTER);
        copyBtn.setBackground(roundedFill(INK, 10));
        copyBtn.setClickable(true);
        copyBtn.setFocusable(true);
        copyBtn.setOnClickListener(v -> copyDiagnosticsToClipboard());
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        copyLp.rightMargin = dp(8);
        btnRow.addView(copyBtn, copyLp);

        TextView clearBtn = label("清空日志", 13, INK_SECONDARY, true);
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setBackground(roundedStrokeFill(SURFACE, BORDER, 10));
        clearBtn.setClickable(true);
        clearBtn.setFocusable(true);
        clearBtn.setOnClickListener(v -> {
            Prefs.clearLandscapeTrace(this);
            Prefs.setLandscapeDiag(this, "");
            refreshDiagnosticsBox();
            Toast.makeText(this, "已清空诊断日志", Toast.LENGTH_SHORT).show();
        });
        btnRow.addView(clearBtn, new LinearLayout.LayoutParams(dp(92), dp(38)));

        diagWrap.addView(btnRow);
        advancedContent.addView(diagWrap);

        root.addView(headerRow);
        addBlock(root, advancedContent, 0, 0);
    }

    private void addFooter(LinearLayout root) {
        TextView footer = label(
                "欢乐时光 v1.2.1  ·  所有界面识别与域名过滤均在本机完成",
                11.5f, INK_TERTIARY, false);
        footer.setGravity(Gravity.CENTER);
        addBlock(root, footer, dp(24), dp(4));
    }

    private static final class RowBundle {
        final LinearLayout row;
        final PillSwitch toggle;

        RowBundle(LinearLayout row, PillSwitch toggle) {
            this.row = row;
            this.toggle = toggle;
        }
    }

    private PillSwitch addSwitchRow(LinearLayout parent, String titleText,
                                    String subtitleText, boolean subItem) {
        RowBundle bundle = createSwitchRow(titleText, subtitleText, subItem);
        parent.addView(bundle.row);
        return bundle.toggle;
    }

    private RowBundle createSwitchRow(String titleText, String subtitleText, boolean subItem) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(subItem ? dp(28) : dp(16), dp(13), dp(16), dp(13));
        applyRowRipple(row);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setPadding(0, 0, dp(14), 0);

        TextView title = label(titleText, subItem ? 14.5f : 15f, INK, false);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(title);

        if (subtitleText != null && !subtitleText.isEmpty()) {
            TextView sub = label(subtitleText, 12, INK_SECONDARY, false);
            sub.setLineSpacing(dp(2), 1f);
            sub.setPadding(0, dp(3), 0, 0);
            textCol.addView(sub);
        }

        row.addView(textCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        PillSwitch toggle = new PillSwitch(this);
        row.addView(toggle, new LinearLayout.LayoutParams(dp(46), dp(26)));

        row.setOnClickListener(v -> toggle.performUserToggle());
        return new RowBundle(row, toggle);
    }

    private void wireActions() {
        statusButton.setOnClickListener(view -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Exception e) {
                Toast.makeText(this, "无法打开系统无障碍设置", Toast.LENGTH_SHORT).show();
            }
        });

        autoSkipSwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setAutoSkip(this, checked);
            }
        });

        landscapeResumeSwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setLandscapeResume(this, checked);
                if (checked && Prefs.forceSkipCountdown(this)) {
                    Prefs.setForceSkipCountdown(this, false);
                    updating = true;
                    forceSkipSwitch.setChecked(false, true);
                    updating = false;
                }
                updateFullscreenSubRowState(checked);
            }
        });

        landscapeFullscreenSwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setLandscapeAutoFullscreen(this, checked);
            }
        });

        closeRewardSwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setCloseRewardWidgets(this, checked);
            }
        });

        coverAdsSwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setCoverAds(this, checked);
            }
        });

        autoReturnSwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setAutoReturn(this, checked);
            }
        });

        globalModeSwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setGlobalMode(this, checked);
            }
        });

        forceSkipSwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setForceSkipCountdown(this, checked);
                if (checked && Prefs.landscapeResume(this)) {
                    Prefs.setLandscapeResume(this, false);
                    updating = true;
                    landscapeResumeSwitch.setChecked(false, true);
                    updateFullscreenSubRowState(false);
                    updating = false;
                    Toast.makeText(this, "已切换为选集跳广告，横屏连播已自动关闭",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        observeOnlySwitch.setListener(checked -> {
            if (!updating) {
                Prefs.setLandscapeObserveOnly(this, checked);
            }
        });

        for (Map.Entry<String, PillSwitch> entry : targetSwitches.entrySet()) {
            final String pkg = entry.getKey();
            entry.getValue().setListener(checked -> {
                if (!updating) {
                    Prefs.setTarget(this, pkg, checked);
                    refreshTargetSubtitles();
                    scheduleDnsTargetRestart();
                }
            });
        }
    }

    private void updateFullscreenSubRowState(boolean landscapeEnabled) {
        if (landscapeFullscreenRow == null) {
            return;
        }
        landscapeFullscreenRow.setVisibility(landscapeEnabled ? View.VISIBLE : View.GONE);
        landscapeFullscreenDivider.setVisibility(landscapeEnabled ? View.VISIBLE : View.GONE);
    }

    private void refreshTargetSubtitles() {
        Map<String, Boolean> installed = TargetApps.installedMap(this);
        Set<String> selected = Prefs.getTargets(this);
        for (String pkg : TargetApps.PACKAGES) {
            TextView sub = targetSubtitles.get(pkg);
            if (sub == null) {
                continue;
            }
            boolean isInstalled = Boolean.TRUE.equals(installed.get(pkg));
            if (!isInstalled) {
                sub.setText("手机未安装");
                sub.setTextColor(INK_TERTIARY);
            } else if (selected.contains(pkg)) {
                sub.setText("已安装 · 守护中");
                sub.setTextColor(OK_GREEN);
            } else {
                sub.setText("已安装 · 未启用");
                sub.setTextColor(INK_SECONDARY);
            }
        }
    }

    private void copyDiagnosticsToClipboard() {
        StringBuilder sb = new StringBuilder();
        sb.append("【欢乐时光 v1.2.1 诊断信息】\n");
        sb.append("设备: ").append(Build.BRAND).append(" ").append(Build.MODEL)
                .append(" (Android ").append(Build.VERSION.RELEASE)
                .append(", SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("无障碍状态: ").append(accessibilityEnabled() ? "已开启" : "未开启").append("\n");
        sb.append("开关: autoSkip=").append(Prefs.autoSkip(this))
                .append(", landscapeResume=").append(Prefs.landscapeResume(this))
                .append(", autoFullscreen=").append(Prefs.landscapeAutoFullscreen(this))
                .append(", observeOnly=").append(Prefs.landscapeObserveOnly(this))
                .append(", forceSkip=").append(Prefs.forceSkipCountdown(this))
                .append(", dnsRunning=").append(DnsFilterVpnService.isRunning()).append("\n");
        sb.append("上下文: ").append(Prefs.lastSeriesTitle(this))
                .append(" / S").append(Prefs.lastSeriesSeason(this))
                .append(" / E").append(Prefs.lastSeriesEpisode(this)).append("\n");
        String recent = Prefs.lastEvent(this);
        if (!recent.isEmpty()) {
            sb.append("最近事件: ").append(recent).append("\n");
        }
        String diag = Prefs.landscapeDiag(this);
        if (!diag.isEmpty()) {
            sb.append("最近快照: ").append(diag).append("\n");
        }
        String trace = Prefs.landscapeTrace(this);
        if (!trace.isEmpty()) {
            sb.append("--- 状态机轨迹 ---\n").append(trace).append("\n");
        }

        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("欢乐时光诊断日志", sb.toString()));
            Toast.makeText(this, "诊断日志已复制，可直接粘贴发送", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshDiagnosticsBox() {
        if (diagBoxText == null) {
            return;
        }
        String recent = Prefs.lastEvent(this);
        String dnsRecent = Prefs.dnsLastEvent(this);
        String diag = Prefs.landscapeDiag(this);
        String trace = Prefs.landscapeTrace(this);

        StringBuilder sb = new StringBuilder();
        sb.append("最近动作：").append(recent.isEmpty() ? "暂无" : recent);
        if (!dnsRecent.isEmpty()) {
            sb.append("\n网络拦截：").append(dnsRecent);
        }
        if (!diag.isEmpty()) {
            sb.append("\n状态快照：").append(diag);
        }
        if (!trace.isEmpty()) {
            String[] lines = trace.split("\n");
            int start = Math.max(0, lines.length - 6);
            sb.append("\n最近轨迹（共 ").append(lines.length).append(" 条）：");
            for (int i = start; i < lines.length; i++) {
                sb.append("\n  ").append(lines[i]);
            }
        }
        diagBoxText.setText(sb.toString());
    }

    private void showLearnedDomains() {
        Set<String> learned = Prefs.getDnsLearnedRules(this);
        Set<String> pending = Prefs.getDnsPendingRules(this);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        list.setPadding(pad, pad, pad, pad);

        if (!pending.isEmpty()) {
            list.addView(label("待确认域名（点击屏蔽）", 14, INK, true));
            for (final String domain : pending) {
                list.addView(domainRow(domain, "屏蔽", () -> {
                    Prefs.addDnsCustomRule(this, domain);
                    Prefs.removeDnsPendingRule(this, domain);
                    DnsFilterVpnService.reloadRules();
                    refresh();
                }));
            }
        }

        if (!learned.isEmpty()) {
            TextView section = label("已自动屏蔽", 14, INK, true);
            section.setPadding(0, dp(14), 0, 0);
            list.addView(section);
            for (final String domain : learned) {
                list.addView(domainRow(domain, "移除", () -> {
                    Prefs.removeDnsLearnedRule(this, domain);
                    DnsFilterVpnService.reloadRules();
                    refresh();
                }));
            }
        }

        if (pending.isEmpty() && learned.isEmpty()) {
            list.addView(label("开启本地过滤后，遇到新广告域名会自动汇总到这里。",
                    13, INK_SECONDARY, false));
        }

        TextView hint = label("提示：仅高置信度的广告域名会自动拦截，其余留待手动确认，防止误伤正片视频流。",
                11.5f, INK_SECONDARY, false);
        hint.setPadding(0, dp(14), 0, 0);
        list.addView(hint);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        new AlertDialog.Builder(this)
                .setTitle("广告域名学习记录")
                .setView(scroll)
                .setPositiveButton("完成", null)
                .show();
    }

    private View domainRow(String domain, String actionText, Runnable onAction) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView name = label(domain, 12.5f, INK, false);
        row.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = label(actionText, 12, ACCENT_DEEP, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(roundedFill(ACCENT_SOFT, 8));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(view -> {
            onAction.run();
            row.setVisibility(View.GONE);
        });
        row.addView(btn, new LinearLayout.LayoutParams(dp(58), dp(32)));
        return row;
    }

    private void toggleDnsFilter() {
        if (DnsFilterVpnService.isRunning()) {
            Prefs.setDnsFilter(this, false);
            Intent stop = new Intent(this, DnsFilterVpnService.class)
                    .setAction(DnsFilterVpnService.ACTION_STOP);
            startService(stop);
            dnsFilterSwitch.setChecked(false, true);
            dnsFilterSwitch.postDelayed(this::refresh, 350);
            return;
        }

        Prefs.setDnsFilter(this, true);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_NOTIFICATIONS);
            return;
        }
        requestVpnPermission();
    }

    private void requestVpnPermission() {
        Intent prepare = VpnService.prepare(this);
        if (prepare != null) {
            try {
                startActivityForResult(prepare, REQUEST_VPN);
            } catch (Exception e) {
                Prefs.setDnsFilter(this, false);
                Toast.makeText(this, "无法打开系统 VPN 授权页", Toast.LENGTH_SHORT).show();
                refresh();
            }
        } else {
            startDnsService();
        }
    }

    private void startDnsService() {
        try {
            Intent service = new Intent(this, DnsFilterVpnService.class);
            startForegroundService(service);
            Toast.makeText(this, "本地域名过滤已开启", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Prefs.setDnsFilter(this, false);
            Toast.makeText(this, "启动失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
        dnsFilterSwitch.postDelayed(this::refresh, 550);
    }

    private void scheduleDnsTargetRestart() {
        if (dnsFilterSwitch == null || !DnsFilterVpnService.isRunning()) {
            return;
        }
        dnsFilterSwitch.removeCallbacks(targetRestartRunnable);
        dnsFilterSwitch.postDelayed(targetRestartRunnable, 700);
    }

    private void restartDnsForTargets() {
        if (!DnsFilterVpnService.isRunning()) {
            refresh();
            return;
        }
        Intent stop = new Intent(this, DnsFilterVpnService.class)
                .setAction(DnsFilterVpnService.ACTION_STOP);
        startService(stop);
        if (Prefs.getTargets(this).isEmpty()) {
            Toast.makeText(this, "未启用任何目标应用，本地过滤已暂停",
                    Toast.LENGTH_SHORT).show();
            dnsFilterSwitch.postDelayed(this::refresh, 500);
            return;
        }
        dnsFilterSwitch.postDelayed(() -> {
            Prefs.setDnsFilter(this, true);
            startDnsService();
        }, 650);
    }

    private void addCustomDnsRule() {
        String raw = dnsRuleInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        String domain = raw;
        if (raw.contains("://")) {
            try {
                domain = Uri.parse(raw).getHost();
            } catch (Exception ignored) {
                domain = null;
            }
        } else {
            int slash = domain.indexOf('/');
            if (slash >= 0) {
                domain = domain.substring(0, slash);
            }
        }
        if (domain != null) {
            domain = domain.trim();
            while (domain.startsWith(".")) {
                domain = domain.substring(1);
            }
            if (domain.startsWith("*.")) {
                domain = domain.substring(2);
            }
            while (domain.endsWith(".")) {
                domain = domain.substring(0, domain.length() - 1);
            }
        }
        if (domain == null || !domain.matches("[a-z0-9][a-z0-9.-]{2,252}")) {
            Toast.makeText(this, "请输入有效域名，例如 ads.example.com",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        Prefs.addDnsCustomRule(this, domain);
        DnsFilterVpnService.reloadRules();
        dnsRuleInput.setText("");
        Toast.makeText(this, "已添加屏蔽规则：" + domain, Toast.LENGTH_SHORT).show();
        refresh();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_VPN) {
            if (resultCode == RESULT_OK) {
                startDnsService();
            } else {
                Prefs.setDnsFilter(this, false);
                Toast.makeText(this, "未授予本地 VPN 权限", Toast.LENGTH_SHORT).show();
                refresh();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS) {
            requestVpnPermission();
        }
    }

    private void refresh() {
        updating = true;
        boolean lsResume = Prefs.landscapeResume(this);
        autoSkipSwitch.setChecked(Prefs.autoSkip(this), false);
        landscapeResumeSwitch.setChecked(lsResume, false);
        landscapeFullscreenSwitch.setChecked(Prefs.landscapeAutoFullscreen(this), false);
        updateFullscreenSubRowState(lsResume);
        closeRewardSwitch.setChecked(Prefs.closeRewardWidgets(this), false);
        coverAdsSwitch.setChecked(Prefs.coverAds(this), false);
        autoReturnSwitch.setChecked(Prefs.autoReturn(this), false);
        globalModeSwitch.setChecked(Prefs.globalMode(this), false);
        forceSkipSwitch.setChecked(Prefs.forceSkipCountdown(this), false);
        observeOnlySwitch.setChecked(Prefs.landscapeObserveOnly(this), false);

        Set<String> targets = Prefs.getTargets(this);
        for (Map.Entry<String, PillSwitch> entry : targetSwitches.entrySet()) {
            entry.getValue().setChecked(targets.contains(entry.getKey()), false);
        }
        refreshTargetSubtitles();

        boolean running = accessibilityEnabled();
        if (running) {
            statusBadge.setText("● 无障碍守护运行中");
            statusBadge.setTextColor(OK_GREEN);
            statusBadge.setBackground(pillDrawable(OK_SOFT));

            statusTitle.setText("一切就绪，安心看剧");
            statusDetail.setText("打开红果短剧即可自动跳过广告；横屏遇到强制读秒广告时，会自动退回竖屏滑到下一集并恢复全屏。");

            statusButton.setText("服务运行正常 · 打开系统无障碍设置");
            statusButton.setTextColor(INK_SECONDARY);
            statusButton.setBackground(roundedFill(SURFACE_SUBTLE, 11));
        } else {
            statusBadge.setText("○ 无障碍服务未开启");
            statusBadge.setTextColor(ACCENT_DEEP);
            statusBadge.setBackground(pillDrawable(ACCENT_SOFT));

            statusTitle.setText("开启辅助服务后即可生效");
            statusDetail.setText("点击下方按钮进入系统无障碍设置，在「已下载的应用」中找到「欢乐时光」并打开开关。");

            statusButton.setText("前往系统设置开启");
            statusButton.setTextColor(Color.WHITE);
            statusButton.setBackground(roundedFill(ACCENT, 11));
        }

        skippedValue.setText(String.valueOf(Prefs.skippedCount(this)));
        dnsBlockedValue.setText(String.valueOf(Prefs.dnsBlockedCount(this)));
        returnedValue.setText(String.valueOf(Prefs.returnCount(this)));

        boolean dnsRunning = DnsFilterVpnService.isRunning();
        dnsFilterSwitch.setChecked(dnsRunning, false);
        if (dnsRunning) {
            dnsRowSubtitle.setText("运行中 · 仅在本机过滤已启用短剧应用的广告请求");
            dnsRowSubtitle.setTextColor(OK_GREEN);
        } else {
            dnsRowSubtitle.setText("借用系统本地 VPN 提前阻断已知广告域名，不连接外部代理");
            dnsRowSubtitle.setTextColor(INK_SECONDARY);
        }

        int learnedCount = Prefs.getDnsLearnedRules(this).size();
        int pendingCount = Prefs.getDnsPendingRules(this).size();
        if (pendingCount > 0) {
            dnsLearnRightText.setText("待确认 " + pendingCount + " · 已屏蔽 " + learnedCount + "  ›");
            dnsLearnRightText.setTextColor(ACCENT_DEEP);
        } else if (learnedCount > 0) {
            dnsLearnRightText.setText("已屏蔽 " + learnedCount + " 个  ›");
            dnsLearnRightText.setTextColor(INK_SECONDARY);
        } else {
            dnsLearnRightText.setText("暂无记录  ›");
            dnsLearnRightText.setTextColor(INK_TERTIARY);
        }

        if (advancedExpanded) {
            refreshDiagnosticsBox();
        }
        updating = false;
    }

    private boolean accessibilityEnabled() {
        if (AdAccessibilityService.isConnected()) {
            return true;
        }
        AccessibilityManager manager = (AccessibilityManager)
                getSystemService(ACCESSIBILITY_SERVICE);
        if (manager != null) {
            for (AccessibilityServiceInfo info :
                    manager.getEnabledAccessibilityServiceList(
                            AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
                if (info.getResolveInfo() == null || info.getResolveInfo().serviceInfo == null) {
                    continue;
                }
                if (getPackageName().equals(info.getResolveInfo().serviceInfo.packageName)
                        && AdAccessibilityService.class.getName()
                        .equals(info.getResolveInfo().serviceInfo.name)) {
                    return true;
                }
            }
        }

        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) {
            return false;
        }
        String expected = new ComponentName(this, AdAccessibilityService.class)
                .flattenToString();
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabled);
        while (splitter.hasNext()) {
            if (expected.equalsIgnoreCase(splitter.next())) {
                return true;
            }
        }
        return false;
    }

    // --- UI Primitives ---

    private void addSectionHeader(LinearLayout root, String text) {
        TextView header = label(text, 13, INK_SECONDARY, true);
        header.setPadding(dp(4), dp(20), dp(4), dp(8));
        root.addView(header);
    }

    private LinearLayout surfaceCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedStrokeFill(SURFACE, BORDER, 16));
        return card;
    }

    private View fullDivider() {
        View v = new View(this);
        v.setBackgroundColor(DIVIDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.8f))));
        return v;
    }

    private View insetDivider() {
        return insetDivider(dp(16));
    }

    private View insetDivider(int leftInsetPx) {
        FrameLayout wrap = new FrameLayout(this);
        View line = new View(this);
        line.setBackgroundColor(DIVIDER);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.8f)));
        lp.leftMargin = leftInsetPx;
        wrap.addView(line, lp);
        return wrap;
    }

    private View verticalDivider() {
        View v = new View(this);
        v.setBackgroundColor(DIVIDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(Math.max(1, dp(0.8f)), dp(24)));
        return v;
    }

    private void applyRowRipple(View row) {
        TypedValue outValue = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)) {
            row.setForeground(getDrawable(outValue.resourceId));
        }
        row.setClickable(true);
        row.setFocusable(true);
    }

    private TextView label(String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private GradientDrawable roundedFill(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable roundedStrokeFill(int fillColor, int strokeColor, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(Math.max(1, dp(0.9f)), strokeColor);
        return d;
    }

    private GradientDrawable pillDrawable(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(999));
        return d;
    }

    private void addBlock(LinearLayout parent, View child, int topMargin, int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, topMargin, 0, bottomMargin);
        parent.addView(child, lp);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /**
     * Smooth modern pill switch that avoids dated Android framework CheckBox/Switch styling.
     */
    private final class PillSwitch extends FrameLayout {
        private final GradientDrawable trackBg;
        private final View thumb;
        private boolean checked;
        private boolean toggleEnabled = true;
        private ToggleListener listener;

        PillSwitch(Context context) {
            super(context);
            trackBg = new GradientDrawable();
            trackBg.setCornerRadius(dp(999));
            trackBg.setColor(TRACK_OFF);
            setBackground(trackBg);

            thumb = new View(context);
            GradientDrawable thumbBg = new GradientDrawable();
            thumbBg.setShape(GradientDrawable.OVAL);
            thumbBg.setColor(Color.WHITE);
            thumb.setBackground(thumbBg);
            thumb.setElevation(dp(1.5f));

            int size = dp(20);
            LayoutParams lp = new LayoutParams(size, size, Gravity.CENTER_VERTICAL | Gravity.START);
            lp.leftMargin = dp(3);
            addView(thumb, lp);

            setClickable(true);
            setFocusable(true);
            setOnClickListener(v -> performUserToggle());
        }

        void setListener(ToggleListener listener) {
            this.listener = listener;
        }

        void setToggleEnabled(boolean enabled) {
            this.toggleEnabled = enabled;
            setEnabled(enabled);
            setClickable(enabled);
            setAlpha(enabled ? 1f : 0.45f);
        }

        void performUserToggle() {
            if (!toggleEnabled) {
                return;
            }
            setChecked(!checked, true);
            if (listener != null) {
                listener.onChanged(checked);
            }
        }

        void setChecked(boolean value, boolean animate) {
            this.checked = value;
            trackBg.setColor(value ? ACCENT : TRACK_OFF);
            float targetX = value ? dp(20) : 0f;
            thumb.animate().cancel();
            if (animate) {
                thumb.animate().translationX(targetX).setDuration(150).start();
            } else {
                thumb.setTranslationX(targetX);
            }
        }
    }
}
