package com.huanleshiguang.app;

/**
 * Experimental "landscape resume" state machine for Hongguo short drama
 * interstitial ads. Pure Java so the whole decision flow can be replayed
 * without an Android device.
 *
 * One round is:
 *   clean landscape playback (source episode N)
 *   -> landscape ad appears (passive onset, source episode still fresh)
 *   -> BACK once
 *   -> portrait clean player, same title/season
 *        episode N   : settle, then SWIPE once
 *        episode N+1 : skip SWIPE
 *   -> wait for stable N+1
 *   -> click the single "全屏观看" button (unless already landscape)
 *   -> verify landscape is restored
 *
 * Every action is issued at most once per round. Any mismatch, timeout or
 * user takeover stops the round and suppresses old ad handling until clean
 * playback is observed again.
 */
final class LandscapeAdSkipper {
    static final String PHOENIX_PACKAGE = "com.phoenix.read";

    enum Action {
        NONE,
        WAIT,
        BACK,
        SWIPE,
        CLICK_FULLSCREEN,
        TAP_FULLSCREEN_FALLBACK
    }

    static final class Config {
        boolean enabled;
        boolean autoFullscreen;
        boolean observeOnly;

        Config(boolean enabled, boolean autoFullscreen, boolean observeOnly) {
            this.enabled = enabled;
            this.autoFullscreen = autoFullscreen;
            this.observeOnly = observeOnly;
        }
    }

    static final class Snapshot {
        String pkg = "";
        boolean targetApp;
        boolean landscape;
        boolean wrongPage;
        boolean seriesUi;
        boolean hasAdBadge;
        boolean hasCountdown;
        boolean hasSwipeHint;
        boolean hasPlayerUi;
        boolean recentUserTouch;
        int fullscreenCandidates;
        int countdownSeconds = -1;
        String title = "";
        int season = -1;
        int episode = -1;
        boolean searchPage;
    }

    static final class Decision {
        final Action action;
        final boolean takeover;
        final String log;
        final String event;
        final boolean completed;
        final int targetEpisode;
        final String title;
        final int season;

        Decision(Action action, boolean takeover, String log, String event,
                 boolean completed, int targetEpisode, String title, int season) {
            this.action = action;
            this.takeover = takeover;
            this.log = log;
            this.event = event;
            this.completed = completed;
            this.targetEpisode = targetEpisode;
            this.title = title;
            this.season = season;
        }
    }

    private static final Decision NONE =
            new Decision(Action.NONE, false, "", "", false, -1, "", -1);

    // Source context from clean playback. Kept alive while the full-screen
    // player hides all labels, up to 30 minutes of continuous ad-free viewing.
    static final long SOURCE_CONFIRM_MS = 350L;
    static final long SOURCE_LABEL_STALE_MS = 30 * 60 * 1000L;
    static final long PLAYBACK_FRESH_MS = 3000L;
    static final long SAMPLE_GAP_MS = 2500L;
    static final int MAX_LANDSCAPE_AUTO_EPISODES = 25;

    // Per-round timings.
    static final long BACK_RESULT_TIMEOUT_MS = 3000L;
    static final long PAGE_SETTLE_MS = 780L;
    static final long PAGE_SETTLE_MAX_MS = 4500L;
    static final long TARGET_TIMEOUT_MS = 6000L;
    static final long FULLSCREEN_FIND_TIMEOUT_MS = 3000L;
    static final long FULLSCREEN_FALLBACK_TAP_MS = 950L;
    static final long FULLSCREEN_VERIFY_TIMEOUT_MS = 6500L;
    static final long LANDSCAPE_VERIFY_SETTLE_MS = 350L;
    static final long SUPPRESS_RELEASE_SETTLE_MS = 500L;

    private static final int PHASE_IDLE = 0;
    private static final int PHASE_SUPPRESSED = 1;
    private static final int PHASE_WAIT_BACK = 2;
    private static final int PHASE_CONFIRM_RETURN = 3;
    private static final int PHASE_WAIT_TARGET = 4;
    private static final int PHASE_WAIT_FULLSCREEN = 5;
    private static final int PHASE_VERIFY_PLAYBACK = 6;

    private int phase = PHASE_IDLE;
    private String suppressReason = "";
    private String lastStopReason = "";

    private String sourceTitle = "";
    private int sourceSeason = -1;
    private int sourceEpisode = -1;
    private long sourceLabelConfirmedAt;
    private long playbackObservedAt;

    private String roundTitle = "";
    private int roundSeason = -1;
    private int roundSourceEpisode = -1;
    private int roundTargetEpisode = -1;
    private int returnFirstEpisode = -1;
    private long roundStartedAt;
    private long phaseStartedAt;
    private int backAttempts;
    private int swipeAttempts;
    private int fullscreenClicks;
    private int fullscreenFallbackTaps;

    private final StabilityTracker sourceCandidate = new StabilityTracker();
    private final StabilityTracker pageTracker = new StabilityTracker();
    private final StabilityTracker targetTracker = new StabilityTracker();
    private final StabilityTracker verifyTracker = new StabilityTracker();
    private final StabilityTracker releaseTracker = new StabilityTracker();

    Decision onScan(Snapshot s, Config cfg, long now) {
        if (s == null || cfg == null) {
            return NONE;
        }
        if (!cfg.enabled) {
            resetAll();
            return NONE;
        }
        if (!s.targetApp || !PHOENIX_PACKAGE.equals(s.pkg)) {
            resetAll();
            return NONE;
        }
        if (isInRound() && cfg.observeOnly) {
            return stop("已切换为仅观察，停止后续动作", now);
        }

        switch (phase) {
            case PHASE_IDLE:
                return handleIdle(s, cfg, now);
            case PHASE_SUPPRESSED:
                return handleSuppressed(s, now);
            case PHASE_WAIT_BACK:
                return handleWaitBack(s, cfg, now);
            case PHASE_CONFIRM_RETURN:
                return handleConfirmReturn(s, cfg, now);
            case PHASE_WAIT_TARGET:
                return handleWaitTarget(s, cfg, now);
            case PHASE_WAIT_FULLSCREEN:
                return handleWaitFullscreen(s, cfg, now);
            case PHASE_VERIFY_PLAYBACK:
                return handleVerifyPlayback(s, now);
            default:
                resetAll();
                return NONE;
        }
    }

    Decision onActionFailed(Action action, long now) {
        if (!isInRound()) {
            return NONE;
        }
        String reason;
        if (action == Action.BACK) {
            reason = "系统返回动作未被接受";
        } else if (action == Action.SWIPE) {
            reason = "上滑手势未被接受";
        } else if (action == Action.CLICK_FULLSCREEN) {
            reason = "点击“全屏观看”失败";
        } else if (action == Action.TAP_FULLSCREEN_FALLBACK) {
            reason = "手势点击“全屏观看”失败";
        } else {
            reason = "动作未执行";
        }
        return stop(reason, now);
    }

    Decision onUserTouch(long now) {
        if (!isInRound()) {
            return null;
        }
        return stop("检测到用户接管", now);
    }

    boolean hasLiveState() {
        return phase != PHASE_IDLE;
    }

    boolean isInRound() {
        return phase >= PHASE_WAIT_BACK && phase <= PHASE_VERIFY_PLAYBACK;
    }

    int roundTargetEpisode() {
        return roundTargetEpisode;
    }

    String lastStopReason() {
        return lastStopReason;
    }

    String debugState(long now) {
        String phaseName;
        switch (phase) {
            case PHASE_SUPPRESSED:
                phaseName = "SUPPRESSED";
                break;
            case PHASE_WAIT_BACK:
                phaseName = "WAIT_BACK";
                break;
            case PHASE_CONFIRM_RETURN:
                phaseName = "CONFIRM_RETURN";
                break;
            case PHASE_WAIT_TARGET:
                phaseName = "WAIT_TARGET";
                break;
            case PHASE_WAIT_FULLSCREEN:
                phaseName = "WAIT_FULLSCREEN";
                break;
            case PHASE_VERIFY_PLAYBACK:
                phaseName = "VERIFY_PLAYBACK";
                break;
            default:
                phaseName = "IDLE";
                break;
        }
        String source = sourceTitle.isEmpty() ? "none"
                : (sourceTitle + "#S" + sourceSeason + "E" + sourceEpisode);
        boolean fresh = !sourceTitle.isEmpty()
                && now - sourceLabelConfirmedAt <= SOURCE_LABEL_STALE_MS
                && now - playbackObservedAt <= PLAYBACK_FRESH_MS;
        return "phase=" + phaseName + " src=" + source + " fresh=" + (fresh ? 1 : 0)
                + " target=" + roundTargetEpisode;
    }

    void resetAll() {
        phase = PHASE_IDLE;
        suppressReason = "";
        lastStopReason = "";
        roundTitle = "";
        roundSeason = -1;
        roundSourceEpisode = -1;
        roundTargetEpisode = -1;
        returnFirstEpisode = -1;
        roundStartedAt = 0;
        phaseStartedAt = 0;
        backAttempts = 0;
        swipeAttempts = 0;
        fullscreenClicks = 0;
        fullscreenFallbackTaps = 0;
        clearSourceRecord();
        resetTrackers();
    }

    private Decision handleIdle(Snapshot s, Config cfg, long now) {
        if (s.wrongPage) {
            clearSourceRecord();
            return NONE;
        }
        boolean cleanComplete = isCleanComplete(s);
        if (cleanComplete) {
            observeLabeledSource(s, now);
        } else if (isLandscapeKeepAlive(s)) {
            keepSourceAlive(s, now);
        }
        if (shouldStartRound(s, now)) {
            return startRound(s, cfg, now);
        }
        return NONE;
    }

    private Decision startRound(Snapshot s, Config cfg, long now) {
        String title = sourceTitle;
        int season = sourceSeason;
        int sourceEp = sourceEpisode;
        int targetEpisode = sourceEp + 1;
        clearSourceRecord();
        resetTrackers();

        roundTitle = title;
        roundSeason = season;
        roundSourceEpisode = sourceEp;
        roundTargetEpisode = targetEpisode;
        returnFirstEpisode = -1;
        roundStartedAt = now;
        phaseStartedAt = now;
        backAttempts = 0;
        swipeAttempts = 0;
        fullscreenClicks = 0;
        fullscreenFallbackTaps = 0;
        lastStopReason = "";

        String base = "landscape round start title=" + title + " season=" + season
                + " source=" + sourceEp + " target=" + targetEpisode;
        if (cfg.observeOnly) {
            phase = PHASE_SUPPRESSED;
            suppressReason = "仅观察";
            return new Decision(Action.WAIT, true, base + " observeOnly=true",
                    "仅观察：横屏第 " + sourceEp + " 集广告，未执行返回/上滑/全屏",
                    false, targetEpisode, title, season);
        }

        // The attempt is recorded before the service dispatches BACK.
        backAttempts = 1;
        phase = PHASE_WAIT_BACK;
        return new Decision(Action.BACK, true, base + " action=BACK",
                "横屏广告：正在从第 " + sourceEp + " 集返回竖屏（目标第 "
                        + targetEpisode + " 集）",
                false, targetEpisode, title, season);
    }

    private Decision handleWaitBack(Snapshot s, Config cfg, long now) {
        if (s.wrongPage) {
            return stop("返回后离开播放器", now);
        }
        if (now - phaseStartedAt > BACK_RESULT_TIMEOUT_MS) {
            return stop("返回后未确认竖屏播放器", now);
        }
        if (adSignal(s) || s.landscape) {
            // Do not shortcut while display is still rotating from landscape
            // to portrait (typically 300-600ms after GLOBAL_ACTION_BACK).
            return waiting();
        }
        // Portrait, ad markers gone: either the player is readable or still
        // loading. Move to the bounded settle stage in both cases.
        if (isCleanComplete(s)) {
            if (!matchesTitleSeason(s)) {
                return stop("返回后剧集或季别不一致", now);
            }
            if (!isAcceptableReturnEpisode(s.episode)) {
                return stop("返回后集数偏离预期: 第 " + s.episode + " 集", now);
            }
        }
        phase = PHASE_CONFIRM_RETURN;
        phaseStartedAt = now;
        returnFirstEpisode = -1;
        pageTracker.reset();
        return handleConfirmReturn(s, cfg, now);
    }

    private Decision handleConfirmReturn(Snapshot s, Config cfg, long now) {
        if (s.wrongPage) {
            return stop("返回后离开播放器", now);
        }
        if (now - phaseStartedAt > PAGE_SETTLE_MAX_MS) {
            return stop("返回后未确认当前集数", now);
        }
        if (adSignal(s) || s.landscape) {
            pageTracker.reset();
            return waiting();
        }
        if (!isCleanComplete(s)) {
            pageTracker.reset();
            return waiting();
        }
        if (!matchesTitleSeason(s)) {
            return stop("返回后剧集或季别不一致", now);
        }
        if (!isAcceptableReturnEpisode(s.episode)) {
            return stop("返回后集数偏离预期: 第 " + s.episode + " 集", now);
        }
        if (returnFirstEpisode <= 0) {
            returnFirstEpisode = s.episode;
        }

        // Case A (normal Hongguo behavior): BACK from a landscape interstitial
        // lands on portrait episode M (M >= roundSourceEpisode, accounting for
        // episodes that auto-advanced in landscape with hidden OSD) and replays
        // episode M from 00:00. Once M settles, calibrate source=M, target=M+1
        // and swipe once.
        if (s.episode == returnFirstEpisode) {
            String key = "source|" + s.title + "|" + s.season + "|" + s.episode;
            if (!pageTracker.observe(key, now, PAGE_SETTLE_MS)) {
                return waiting();
            }
            pageTracker.reset();
            if (s.recentUserTouch) {
                return stop("检测到用户触摸，取消上滑", now);
            }
            roundSourceEpisode = s.episode;
            roundTargetEpisode = s.episode + 1;
            // Record the swipe before dispatch; it is never retried.
            swipeAttempts = 1;
            phase = PHASE_WAIT_TARGET;
            phaseStartedAt = now;
            targetTracker.reset();
            return new Decision(Action.SWIPE, true,
                    "landscape round action=SWIPE title=" + roundTitle
                            + " season=" + roundSeason + " from=" + roundSourceEpisode
                            + " target=" + roundTargetEpisode,
                    "横屏续播：第 " + roundSourceEpisode + " 集已稳定，正在上滑进入第 "
                            + roundTargetEpisode + " 集",
                    false, roundTargetEpisode, roundTitle, roundSeason);
        }

        // Case B: portrait initially showed M (returnFirstEpisode), then the
        // app auto-advanced on its own to M+1 before the settle window finished.
        if (s.episode == returnFirstEpisode + 1) {
            String key = "target|" + s.title + "|" + s.season + "|" + s.episode;
            if (!pageTracker.observe(key, now, PAGE_SETTLE_MS)) {
                return waiting();
            }
            pageTracker.reset();
            roundSourceEpisode = returnFirstEpisode;
            roundTargetEpisode = s.episode;
            return enterPostTarget(cfg, s, now, "auto-advanced during portrait settle");
        }

        return stop("返回后集数偏离预期: 第 " + s.episode + " 集", now);
    }

    private boolean isAcceptableReturnEpisode(int episode) {
        return episode >= roundSourceEpisode
                && episode <= roundSourceEpisode + MAX_LANDSCAPE_AUTO_EPISODES;
    }

    private Decision handleWaitTarget(Snapshot s, Config cfg, long now) {
        if (s.wrongPage) {
            return stop("上滑后离开播放器", now);
        }
        if (now - phaseStartedAt > TARGET_TIMEOUT_MS) {
            return stop("上滑后未在时限内确认第 " + roundTargetEpisode + " 集", now);
        }
        if (adSignal(s)) {
            targetTracker.reset();
            return waiting();
        }
        if (!isCleanComplete(s)) {
            targetTracker.reset();
            return waiting();
        }
        if (!matchesTitleSeason(s)) {
            return stop("上滑后剧集或季别不一致", now);
        }
        if (s.episode == roundTargetEpisode) {
            String key = "target|" + s.title + "|" + s.season + "|" + s.episode;
            if (!targetTracker.observe(key, now, PAGE_SETTLE_MS)) {
                return waiting();
            }
            targetTracker.reset();
            return enterPostTarget(cfg, s, now, "after swipe");
        }
        if (s.episode == roundSourceEpisode) {
            // Still on N: wait, but never issue a second swipe.
            targetTracker.reset();
            return waiting();
        }
        return stop("上滑后集数偏离目标: 第 " + s.episode + " 集", now);
    }

    private Decision enterPostTarget(Config cfg, Snapshot s, long now, String reason) {
        if (s.landscape) {
            phase = PHASE_VERIFY_PLAYBACK;
            phaseStartedAt = now;
            verifyTracker.reset();
            return waiting();
        }
        if (!cfg.autoFullscreen) {
            return finishRound("landscape round reached target=" + roundTargetEpisode
                            + " in portrait, autoFullscreen=false (" + reason + ")",
                    "红果横屏续播：已到第 " + roundTargetEpisode
                            + " 集竖屏（自动恢复全屏已关闭）",
                    false, now);
        }
        phase = PHASE_WAIT_FULLSCREEN;
        phaseStartedAt = now;
        return waiting();
    }

    private Decision handleWaitFullscreen(Snapshot s, Config cfg, long now) {
        if (s.wrongPage) {
            return stop("等待全屏入口时离开播放器", now);
        }
        if (now - phaseStartedAt > FULLSCREEN_FIND_TIMEOUT_MS) {
            return stop("未找到唯一可点击的“全屏观看”", now);
        }
        if (adSignal(s)) {
            return waiting();
        }
        if (s.landscape) {
            if (isCleanComplete(s)) {
                if (!matchesTitleSeason(s)) {
                    return stop("等待全屏入口时剧集或季别不一致", now);
                }
                if (s.episode != roundTargetEpisode) {
                    return stop("等待全屏入口时集数偏离: 第 " + s.episode + " 集", now);
                }
            }
            // Either the user rotated manually or the app restored landscape
            // on its own; verify instead of clicking again.
            phase = PHASE_VERIFY_PLAYBACK;
            phaseStartedAt = now;
            verifyTracker.reset();
            return waiting();
        }
        if (!isCleanComplete(s)) {
            return waiting();
        }
        if (!matchesTitleSeason(s)) {
            return stop("等待全屏入口时剧集或季别不一致", now);
        }
        if (s.episode != roundTargetEpisode) {
            return stop("等待全屏入口时集数偏离: 第 " + s.episode + " 集", now);
        }
        if (s.recentUserTouch) {
            return stop("检测到用户触摸，取消全屏点击", now);
        }
        if (s.fullscreenCandidates == 1) {
            fullscreenClicks = 1;
            phase = PHASE_VERIFY_PLAYBACK;
            phaseStartedAt = now;
            verifyTracker.reset();
            return new Decision(Action.CLICK_FULLSCREEN, true,
                    "landscape round action=CLICK_FULLSCREEN title=" + roundTitle
                            + " season=" + roundSeason + " episode=" + roundTargetEpisode,
                    "横屏续播：第 " + roundTargetEpisode
                            + " 集已稳定，正在点击“全屏观看”恢复横屏",
                    false, roundTargetEpisode, roundTitle, roundSeason);
        }
        // Zero candidates or more than one: keep waiting until the find
        // timeout, then stop without a coordinate fallback.
        return waiting();
    }

    private Decision handleVerifyPlayback(Snapshot s, long now) {
        if (s.wrongPage) {
            return stop("恢复横屏时离开播放器", now);
        }
        if (now - phaseStartedAt > FULLSCREEN_VERIFY_TIMEOUT_MS) {
            return stop("点击全屏后未恢复横屏", now);
        }
        if (adSignal(s)) {
            verifyTracker.reset();
            return waiting();
        }
        if (!s.landscape) {
            verifyTracker.reset();
            if (fullscreenClicks == 1
                    && fullscreenFallbackTaps == 0
                    && now - phaseStartedAt >= FULLSCREEN_FALLBACK_TAP_MS
                    && !s.recentUserTouch
                    && s.fullscreenCandidates == 1
                    && isCleanComplete(s)
                    && matchesTitleSeason(s)
                    && s.episode == roundTargetEpisode) {
                fullscreenFallbackTaps = 1;
                return new Decision(Action.TAP_FULLSCREEN_FALLBACK, true,
                        "landscape round action=TAP_FULLSCREEN_FALLBACK title=" + roundTitle
                                + " season=" + roundSeason + " episode=" + roundTargetEpisode,
                        "横屏续播：第 " + roundTargetEpisode
                                + " 集未响应无障碍点击，改用手势点击“全屏观看”",
                        false, roundTargetEpisode, roundTitle, roundSeason);
            }
            return waiting();
        }
        if (s.episode > 0 && s.episode != roundTargetEpisode) {
            return stop("全屏后集数偏离目标: 第 " + s.episode + " 集", now);
        }
        if (!s.title.isEmpty() && !isCompatibleTitle(roundTitle, s.title)) {
            return stop("全屏后剧集不一致", now);
        }
        if (s.season > 0 && s.season != roundSeason) {
            return stop("全屏后季别不一致", now);
        }
        int knownEpisode = s.episode > 0 ? s.episode : roundTargetEpisode;
        String knownTitle = s.title.isEmpty() ? roundTitle : s.title;
        int knownSeason = s.season > 0 ? s.season : roundSeason;
        String key = "verify|" + knownEpisode + "|" + knownTitle + "|" + knownSeason;
        if (!verifyTracker.observe(key, now, LANDSCAPE_VERIFY_SETTLE_MS)) {
            return waiting();
        }
        verifyTracker.reset();
        boolean fullyConfirmed = s.episode == roundTargetEpisode
                && isCompatibleTitle(roundTitle, s.title) && s.season == roundSeason;
        setSource(roundTitle, roundSeason, roundTargetEpisode, now);
        phase = PHASE_IDLE;
        suppressReason = "";
        String log = fullyConfirmed
                ? "landscape round complete title=" + roundTitle + " season=" + roundSeason
                + " source=" + roundSourceEpisode + " target=" + roundTargetEpisode
                + " fullyConfirmed=true"
                : "landscape round complete title=" + roundTitle + " season=" + roundSeason
                + " source=" + roundSourceEpisode + " target=" + roundTargetEpisode
                + " fullyConfirmed=false playbackNeedsManualCheck=true";
        String event = fullyConfirmed
                ? "红果横屏续播：第 " + roundSourceEpisode + " 集 → 第 "
                + roundTargetEpisode + " 集，已恢复横屏"
                : "红果横屏续播：已恢复横屏（第 " + roundTargetEpisode + " 集播放待人工核验）";
        return new Decision(Action.NONE, true, log, event, true,
                roundTargetEpisode, roundTitle, roundSeason);
    }

    private Decision handleSuppressed(Snapshot s, long now) {
        if (s.wrongPage) {
            releaseTracker.reset();
            return waiting();
        }
        if (adSignal(s)) {
            releaseTracker.reset();
            return waiting();
        }
        String key;
        if (isCleanComplete(s)) {
            key = "labeled|" + s.title + "|" + s.season + "|" + s.episode;
        } else if (s.landscape && s.seriesUi) {
            key = "landscapeHidden";
        } else {
            releaseTracker.reset();
            return waiting();
        }
        if (!releaseTracker.observe(key, now, SUPPRESS_RELEASE_SETTLE_MS)) {
            return waiting();
        }
        releaseTracker.reset();
        phase = PHASE_IDLE;
        suppressReason = "";
        clearSourceRecord();
        if (isCleanComplete(s)) {
            observeLabeledSource(s, now);
        }
        return NONE;
    }

    private Decision finishRound(String log, String event, boolean fullyConfirmed, long now) {
        setSource(roundTitle, roundSeason, roundTargetEpisode, now);
        phase = PHASE_IDLE;
        suppressReason = "";
        return new Decision(Action.NONE, true, log, event, true,
                roundTargetEpisode, roundTitle, roundSeason);
    }

    private Decision stop(String reason, long now) {
        String msg = "landscape round stop: " + reason
                + (roundTitle.isEmpty() ? "" : " title=" + roundTitle
                + " season=" + roundSeason + " source=" + roundSourceEpisode
                + " target=" + roundTargetEpisode);
        String event = "横屏续播已停止：" + reason;
        phase = PHASE_SUPPRESSED;
        suppressReason = reason;
        lastStopReason = reason;
        phaseStartedAt = now;
        clearSourceRecord();
        resetTrackers();
        return new Decision(Action.WAIT, true, msg, event, false,
                roundTargetEpisode, roundTitle, roundSeason);
    }

    private Decision waiting() {
        return new Decision(Action.WAIT, true, "", "", false,
                roundTargetEpisode, roundTitle, roundSeason);
    }

    private boolean shouldStartRound(Snapshot s, long now) {
        return s.landscape
                && !s.wrongPage
                && adSignal(s)
                && !s.recentUserTouch
                && hasFreshSource(now);
    }

    private static boolean adSignal(Snapshot s) {
        return s.hasAdBadge
                || s.hasSwipeHint
                || s.hasCountdown;
    }

    private static boolean isCleanComplete(Snapshot s) {
        return !s.wrongPage
                && !adSignal(s)
                && s.episode > 0
                && s.season > 0
                && s.title != null && !s.title.isEmpty();
    }

    private static boolean isLandscapeKeepAlive(Snapshot s) {
        return s.landscape
                && !s.wrongPage
                && !adSignal(s);
    }

    private boolean matchesTitleSeason(Snapshot s) {
        return isCompatibleTitle(roundTitle, s.title) && roundSeason == s.season;
    }

    static boolean isCompatibleTitle(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        String a = stripEllipsis(expected);
        String b = stripEllipsis(actual);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        int minLen = Math.min(a.length(), b.length());
        if (minLen >= 5 && (a.startsWith(b) || b.startsWith(a))) {
            return true;
        }
        return false;
    }

    private static String stripEllipsis(String value) {
        String s = value.replace("\uFFFC", "").replace("…", "").replace("...", "").trim();
        return s;
    }

    private boolean hasFreshSource(long now) {
        return !sourceTitle.isEmpty()
                && sourceSeason > 0
                && sourceEpisode > 0
                && now - sourceLabelConfirmedAt <= SOURCE_LABEL_STALE_MS
                && now - playbackObservedAt <= PLAYBACK_FRESH_MS;
    }

    private void observeLabeledSource(Snapshot s, long now) {
        String key = s.title + "\u0001" + s.season + "\u0001" + s.episode;
        String current = sourceTitle + "\u0001" + sourceSeason + "\u0001" + sourceEpisode;
        if (key.equals(current)) {
            sourceLabelConfirmedAt = now;
            playbackObservedAt = now;
            sourceCandidate.reset();
            return;
        }
        // Same series & season advancing forward (e.g., landscape OSD briefly
        // flashes the new episode for a single scan before hiding again):
        // update sourceEpisode immediately instead of wiping source to none.
        if (!sourceTitle.isEmpty()
                && isCompatibleTitle(sourceTitle, s.title)
                && sourceSeason == s.season
                && s.episode >= sourceEpisode
                && s.episode <= sourceEpisode + MAX_LANDSCAPE_AUTO_EPISODES) {
            if (s.title.length() > sourceTitle.length()
                    && !s.title.contains("…") && !s.title.contains("...")) {
                sourceTitle = s.title;
            }
            sourceEpisode = s.episode;
            sourceLabelConfirmedAt = now;
            playbackObservedAt = now;
            sourceCandidate.reset();
            return;
        }
        // Different series/season or backward jump: invalidate old source immediately
        // so a manual jump can never be attributed to the previous context.
        sourceTitle = "";
        sourceSeason = -1;
        sourceEpisode = -1;
        sourceLabelConfirmedAt = 0;
        playbackObservedAt = 0;
        if (sourceCandidate.observe(key, now, SOURCE_CONFIRM_MS)) {
            sourceTitle = s.title;
            sourceSeason = s.season;
            sourceEpisode = s.episode;
            sourceLabelConfirmedAt = now;
            playbackObservedAt = now;
            sourceCandidate.reset();
        }
    }

    private void keepSourceAlive(Snapshot s, long now) {
        if (sourceTitle.isEmpty() || sourceSeason <= 0 || sourceEpisode <= 0) {
            return;
        }
        if (now - sourceLabelConfirmedAt > SOURCE_LABEL_STALE_MS) {
            return;
        }
        playbackObservedAt = now;
        if (s != null && s.episode >= sourceEpisode
                && s.episode <= sourceEpisode + MAX_LANDSCAPE_AUTO_EPISODES
                && (s.title == null || s.title.isEmpty() || isCompatibleTitle(sourceTitle, s.title))
                && (s.season <= 0 || sourceSeason == s.season)) {
            if (s.episode > sourceEpisode) {
                sourceEpisode = s.episode;
            }
            sourceLabelConfirmedAt = now;
        }
    }

    private void setSource(String title, int season, int episode, long now) {
        sourceTitle = title == null ? "" : title;
        sourceSeason = season;
        sourceEpisode = episode;
        sourceLabelConfirmedAt = now;
        playbackObservedAt = now;
        sourceCandidate.reset();
    }

    private void clearSourceRecord() {
        sourceTitle = "";
        sourceSeason = -1;
        sourceEpisode = -1;
        sourceLabelConfirmedAt = 0;
        playbackObservedAt = 0;
        sourceCandidate.reset();
    }

    private void resetTrackers() {
        pageTracker.reset();
        targetTracker.reset();
        verifyTracker.reset();
        releaseTracker.reset();
    }

    private static final class StabilityTracker {
        private String key = "";
        private long since;
        private int count;
        private long lastAt;

        boolean observe(String newKey, long now, long settleMs) {
            if (newKey != null && newKey.equals(key)
                    && lastAt > 0 && now >= lastAt
                    && now - lastAt <= SAMPLE_GAP_MS) {
                lastAt = now;
                count++;
                return count >= 2 && now - since >= settleMs;
            }
            key = newKey == null ? "" : newKey;
            since = now;
            count = 1;
            lastAt = now;
            return false;
        }

        void reset() {
            key = "";
            since = 0;
            count = 0;
            lastAt = 0;
        }
    }
}
