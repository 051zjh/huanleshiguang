package com.huanleshiguang.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LandscapeAdSkipperTest {
    private static final String TITLE = "测试短剧第三季";
    private static final int SEASON = 1;
    private static final LandscapeAdSkipper.Config CFG =
            new LandscapeAdSkipper.Config(true, true, false);

    private static LandscapeAdSkipper.Snapshot clean(boolean landscape, int episode) {
        LandscapeAdSkipper.Snapshot s = new LandscapeAdSkipper.Snapshot();
        s.pkg = LandscapeAdSkipper.PHOENIX_PACKAGE;
        s.targetApp = true;
        s.landscape = landscape;
        s.seriesUi = true;
        s.hasPlayerUi = !landscape;
        s.title = TITLE;
        s.season = SEASON;
        s.episode = episode;
        return s;
    }

    private static LandscapeAdSkipper.Snapshot withButton(
            LandscapeAdSkipper.Snapshot base, int candidates) {
        base.fullscreenCandidates = candidates;
        base.hasPlayerUi = true;
        return base;
    }

    private static LandscapeAdSkipper.Snapshot ad(boolean landscape) {
        LandscapeAdSkipper.Snapshot s = new LandscapeAdSkipper.Snapshot();
        s.pkg = LandscapeAdSkipper.PHOENIX_PACKAGE;
        s.targetApp = true;
        s.landscape = landscape;
        s.seriesUi = true;
        s.hasAdBadge = true;
        return s;
    }

    private static void confirmSource(LandscapeAdSkipper skipper,
                                      LandscapeAdSkipper.Snapshot s, long t) {
        LandscapeAdSkipper.Decision first = skipper.onScan(s, CFG, t);
        assertFalse(first.takeover);
        LandscapeAdSkipper.Decision second = skipper.onScan(s, CFG, t + 500);
        assertFalse(second.takeover);
    }

    /** Drives a round from BACK to the stable target in portrait. */
    private static long reachWaitFullscreen(LandscapeAdSkipper skipper, long t,
                                            boolean sourceAtReturn) {
        LandscapeAdSkipper.Decision d = skipper.onScan(clean(false, 12), CFG, t);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        t += 600;
        d = skipper.onScan(clean(false, 12), CFG, t);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        t += 1300; // >= 1.8s since first portrait reading
        d = skipper.onScan(clean(false, 12), CFG, t);
        if (sourceAtReturn) {
            assertEquals(LandscapeAdSkipper.Action.SWIPE, d.action);
        }
        t += 500;
        d = skipper.onScan(withButton(clean(false, 13), 1), CFG, t);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        t += 1900; // target settled for >= 1.8s
        d = skipper.onScan(withButton(clean(false, 13), 1), CFG, t);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        return t;
    }

    @Test
    public void t01_normalRoundBackSwipeFullscreenVerify() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        t += 900;
        LandscapeAdSkipper.Decision d = skipper.onScan(ad(true), CFG, t);
        assertEquals(LandscapeAdSkipper.Action.BACK, d.action);
        assertTrue(d.takeover);
        assertEquals(13, d.targetEpisode);

        // Same ad keeps updating: only WAIT, never a second BACK.
        d = skipper.onScan(ad(true), CFG, t + 300);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(ad(false), CFG, t + 600);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);

        long p = t + 900;
        d = skipper.onScan(clean(false, 12), CFG, p);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(false, 12), CFG, p + 600);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(false, 12), CFG, p + 1900);
        assertEquals(LandscapeAdSkipper.Action.SWIPE, d.action);

        // Still N after the swipe: wait, never swipe again.
        d = skipper.onScan(clean(false, 12), CFG, p + 2200);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(false, 12), CFG, p + 3000);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);

        long q = p + 3300;
        d = skipper.onScan(clean(false, 13), CFG, q);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(withButton(clean(false, 13), 1), CFG, q + 1900);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(withButton(clean(false, 13), 1), CFG, q + 2000);
        assertEquals(LandscapeAdSkipper.Action.CLICK_FULLSCREEN, d.action);

        // After click: portrait still, then landscape restored and settled.
        d = skipper.onScan(withButton(clean(false, 13), 1), CFG, q + 2200);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(true, 13), CFG, q + 2600);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(true, 13), CFG, q + 3100);
        assertTrue(d.completed);
        assertTrue(d.takeover);
        assertEquals(13, d.targetEpisode);
        assertEquals(LandscapeAdSkipper.Action.NONE, d.action);
    }

    @Test
    public void t02_multiEpisodeSilentLandscapeAdvanceCalibratesAndSwipesToNext() {
        // Real-device scenario (e.g. entered landscape on 541, auto-played 542
        // with hidden OSD, ad appeared after 542, BACK landed on portrait 542
        // replaying 542 from 00:00): must calibrate source=542, target=543,
        // swipe once to 543, then click fullscreen.
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        LandscapeAdSkipper.Decision d = skipper.onScan(ad(true), CFG, t + 900);
        assertEquals(LandscapeAdSkipper.Action.BACK, d.action);

        long p = t + 1200;
        d = skipper.onScan(clean(false, 13), CFG, p);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(false, 13), CFG, p + 600);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(false, 13), CFG, p + 1500);
        assertEquals(LandscapeAdSkipper.Action.SWIPE, d.action);
        assertEquals(14, d.targetEpisode);

        long q = p + 1800;
        d = skipper.onScan(withButton(clean(false, 14), 1), CFG, q);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(withButton(clean(false, 14), 1), CFG, q + 1500);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(withButton(clean(false, 14), 1), CFG, q + 1600);
        assertEquals(LandscapeAdSkipper.Action.CLICK_FULLSCREEN, d.action);

        d = skipper.onScan(clean(true, 14), CFG, q + 1900);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(true, 14), CFG, q + 2400);
        assertTrue(d.completed);
        assertEquals(14, d.targetEpisode);
    }

    @Test
    public void t03_midRotationLandscapeFrameAfterBackWaitsForPortrait() {
        // Real-device race on Android 16: ~280ms after GLOBAL_ACTION_BACK, the
        // ad overlay closes before WindowManager finishes rotating from
        // landscape to portrait. Must NOT shortcut to VERIFY_PLAYBACK.
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);

        long p = t + 1180;
        // Still landscape mid-rotation, reading episode 13 beneath closed ad:
        LandscapeAdSkipper.Decision d = skipper.onScan(clean(true, 13), CFG, p);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);

        // Display finishes rotating to portrait at +500ms on episode 13:
        d = skipper.onScan(clean(false, 13), CFG, p + 300);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(false, 13), CFG, p + 1800);
        assertEquals(LandscapeAdSkipper.Action.SWIPE, d.action);
        assertEquals(14, d.targetEpisode);
    }

    @Test
    public void t04_briefSourceThenAutoAdvanceCancelsSwipe() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);

        long p = t + 1200;
        LandscapeAdSkipper.Decision d = skipper.onScan(clean(false, 12), CFG, p);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(false, 12), CFG, p + 700);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        // App auto-advances before the 1.8s source settle completes.
        d = skipper.onScan(withButton(clean(false, 13), 1), CFG, p + 1000);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(withButton(clean(false, 13), 1), CFG, p + 2800);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(withButton(clean(false, 13), 1), CFG, p + 2900);
        assertEquals(LandscapeAdSkipper.Action.CLICK_FULLSCREEN, d.action);
        d = skipper.onScan(clean(true, 13), CFG, p + 3200);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(clean(true, 13), CFG, p + 3700);
        assertTrue(d.completed);
    }

    @Test
    public void t05_adStillVisibleStopsAndOldPipelineStaysSuppressed() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        long backAt = t + 900;
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, backAt).action);

        LandscapeAdSkipper.Decision d = null;
        for (long dt = 300; dt <= 3000; dt += 300) {
            d = skipper.onScan(ad(false), CFG, backAt + dt);
            assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
            assertTrue(d.takeover);
        }
        assertNotNull(d);
        d = skipper.onScan(ad(false), CFG, backAt + 3100);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.event.contains("已停止"));

        // Old ad handlers remain blocked while the ad is still there.
        d = skipper.onScan(ad(false), CFG, backAt + 5000);
        assertTrue(d.takeover);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);

        // Release only after clean playback settles.
        d = skipper.onScan(clean(false, 12), CFG, backAt + 6000);
        assertTrue(d.takeover);
        d = skipper.onScan(clean(false, 12), CFG, backAt + 6600);
        assertFalse(d.takeover);
        assertEquals(LandscapeAdSkipper.Action.NONE, d.action);
    }

    @Test
    public void t06_historyOrWrongPageStopsWithoutOldRecovery() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);

        LandscapeAdSkipper.Snapshot history = clean(false, 12);
        history.wrongPage = true;
        LandscapeAdSkipper.Decision d = skipper.onScan(history, CFG, t + 1200);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.event.contains("离开播放器"));
        assertFalse(d.completed);

        // While still on the wrong page, old handlers are still blocked.
        for (long dt = 1500; dt <= 4000; dt += 500) {
            d = skipper.onScan(history, CFG, t + dt);
            assertTrue(d.takeover);
            assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        }
        // Only a stable clean player releases control.
        d = skipper.onScan(clean(false, 13), CFG, t + 5000);
        assertTrue(d.takeover);
        d = skipper.onScan(clean(false, 13), CFG, t + 5600);
        assertFalse(d.takeover);
    }

    @Test
    public void t07_differentSeasonOrTitleStops() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);

        LandscapeAdSkipper.Snapshot otherSeason = clean(false, 12);
        otherSeason.season = 2;
        LandscapeAdSkipper.Decision d =
                skipper.onScan(otherSeason, CFG, t + 1200);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.event.contains("不一致"));
        assertFalse(d.completed);

        // Reset and check a different title.
        skipper.resetAll();
        t = 10000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);
        LandscapeAdSkipper.Snapshot otherTitle = clean(false, 12);
        otherTitle.title = "另一部短剧";
        d = skipper.onScan(otherTitle, CFG, t + 1200);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.event.contains("不一致"));
    }

    @Test
    public void t08_swipeNeverRetriedAndTimesOut() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);
        long p = t + 1200;
        skipper.onScan(clean(false, 12), CFG, p);
        skipper.onScan(clean(false, 12), CFG, p + 600);
        LandscapeAdSkipper.Decision d =
                skipper.onScan(clean(false, 12), CFG, p + 1900);
        assertEquals(LandscapeAdSkipper.Action.SWIPE, d.action);
        long swipeAt = p + 1900;

        int actions = 0;
        boolean stopped = false;
        for (long dt = 300; dt <= 7000; dt += 300) {
            d = skipper.onScan(clean(false, 12), CFG, swipeAt + dt);
            if (d.action != LandscapeAdSkipper.Action.WAIT
                    && d.action != LandscapeAdSkipper.Action.NONE) {
                actions++;
            }
            if (d.event.contains("已停止")) {
                stopped = true;
            }
        }
        assertEquals(0, actions);
        assertTrue(stopped);
    }

    @Test
    public void t09_fullscreenMustBeUniqueAndClickOnce() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);
        long waitAt = reachWaitFullscreen(skipper, t + 1200, true);

        int clicks = 0;
        LandscapeAdSkipper.Decision d = null;
        for (long dt = 200; dt <= 3200; dt += 300) {
            d = skipper.onScan(withButton(clean(false, 13), 2), CFG, waitAt + dt);
            if (d.action == LandscapeAdSkipper.Action.CLICK_FULLSCREEN) {
                clicks++;
            }
        }
        assertEquals(0, clicks);
        assertTrue(d.event.contains("全屏观看"));
    }

    @Test
    public void t10_fullscreenClickNotRepeatedWhenStillPortrait() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);
        long waitAt = reachWaitFullscreen(skipper, t + 1200, true);
        LandscapeAdSkipper.Decision d =
                skipper.onScan(withButton(clean(false, 13), 1), CFG, waitAt + 100);
        assertEquals(LandscapeAdSkipper.Action.CLICK_FULLSCREEN, d.action);
        long clickAt = waitAt + 100;

        int clicks = 0;
        int fallbackTaps = 0;
        for (long dt = 300; dt <= 6800; dt += 300) {
            d = skipper.onScan(withButton(clean(false, 13), 1), CFG, clickAt + dt);
            if (d.action == LandscapeAdSkipper.Action.CLICK_FULLSCREEN) {
                clicks++;
            } else if (d.action == LandscapeAdSkipper.Action.TAP_FULLSCREEN_FALLBACK) {
                fallbackTaps++;
            }
        }
        assertEquals(0, clicks);
        assertEquals(1, fallbackTaps);
        assertTrue(d.event.contains("已停止"));
    }

    @Test
    public void t11_userTouchCancelsPendingActions() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);
        long p = t + 1200;
        LandscapeAdSkipper.Decision d = skipper.onScan(clean(false, 12), CFG, p);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onUserTouch(p + 300);
        assertNotNull(d);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.event.contains("用户接管"));
        assertNull(skipper.onUserTouch(p + 400));

        // Even after N would have settled, no swipe is issued.
        d = skipper.onScan(clean(false, 12), CFG, p + 500);
        assertTrue(d.takeover);
        assertFalse(d.action == LandscapeAdSkipper.Action.SWIPE);
        d = skipper.onScan(clean(false, 12), CFG, p + 1000);
        assertFalse(d.takeover);
        assertEquals(LandscapeAdSkipper.Action.NONE, d.action);
    }

    @Test
    public void t12_portraitOtherPackageDisabledAndObserveOnlyDoNotAct() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        // Portrait ad on top of a known source: never triggers.
        confirmSource(skipper, clean(true, 12), t);
        LandscapeAdSkipper.Decision d =
                skipper.onScan(ad(false), CFG, t + 900);
        assertFalse(d.takeover);
        assertEquals(LandscapeAdSkipper.Action.NONE, d.action);

        // Other app: never triggers.
        LandscapeAdSkipper.Snapshot otherPkg = ad(true);
        otherPkg.pkg = "com.kylin.read";
        d = skipper.onScan(otherPkg, CFG, t + 1000);
        assertFalse(d.takeover);
        assertEquals(LandscapeAdSkipper.Action.NONE, d.action);

        // Disabled experimental mode: never triggers.
        confirmSource(skipper, clean(true, 12), t + 2000);
        LandscapeAdSkipper.Config disabled =
                new LandscapeAdSkipper.Config(false, true, false);
        d = skipper.onScan(ad(true), disabled, t + 3000);
        assertFalse(d.takeover);

        // Observe only: takes over to block old rules, but no action.
        confirmSource(skipper, clean(true, 12), t + 4000);
        LandscapeAdSkipper.Config observe =
                new LandscapeAdSkipper.Config(true, true, true);
        d = skipper.onScan(ad(true), observe, t + 5000);
        assertTrue(d.takeover);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.event.contains("仅观察"));
        assertFalse(d.completed);
        d = skipper.onScan(ad(true), observe, t + 5500);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.takeover);
    }

    @Test
    public void t14_nextIndependentRoundUsesAdvancedTarget() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);
        long p = t + 1200;
        skipper.onScan(clean(false, 12), CFG, p);
        skipper.onScan(clean(false, 12), CFG, p + 600);
        skipper.onScan(clean(false, 12), CFG, p + 1900);
        long q = p + 2200;
        skipper.onScan(withButton(clean(false, 13), 1), CFG, q);
        skipper.onScan(withButton(clean(false, 13), 1), CFG, q + 1900);
        assertEquals(LandscapeAdSkipper.Action.CLICK_FULLSCREEN,
                skipper.onScan(withButton(clean(false, 13), 1), CFG, q + 2000).action);
        skipper.onScan(clean(true, 13), CFG, q + 2300);
        LandscapeAdSkipper.Decision done =
                skipper.onScan(clean(true, 13), CFG, q + 2800);
        assertTrue(done.completed);

        // Next independent landscape interstitial in the same playback session.
        LandscapeAdSkipper.Decision next =
                skipper.onScan(ad(true), CFG, q + 3300);
        assertEquals(LandscapeAdSkipper.Action.BACK, next.action);
        assertEquals(14, next.targetEpisode);
    }

    @Test
    public void t15_landscapeRestoredButUnreadableMarksManualCheck() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        assertEquals(LandscapeAdSkipper.Action.BACK,
                skipper.onScan(ad(true), CFG, t + 900).action);
        long waitAt = reachWaitFullscreen(skipper, t + 1200, true);
        assertEquals(LandscapeAdSkipper.Action.CLICK_FULLSCREEN,
                skipper.onScan(withButton(clean(false, 13), 1), CFG, waitAt + 100).action);

        LandscapeAdSkipper.Snapshot hidden = new LandscapeAdSkipper.Snapshot();
        hidden.pkg = LandscapeAdSkipper.PHOENIX_PACKAGE;
        hidden.targetApp = true;
        hidden.landscape = true;
        hidden.seriesUi = true;
        LandscapeAdSkipper.Decision d = skipper.onScan(hidden, CFG, waitAt + 500);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        d = skipper.onScan(hidden, CFG, waitAt + 1000);
        assertTrue(d.completed);
        assertTrue(d.event.contains("待人工核验"));
    }

    @Test
    public void actionFailureStopsRoundWithoutRetry() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 12), t);
        LandscapeAdSkipper.Decision d =
                skipper.onScan(ad(true), CFG, t + 900);
        assertEquals(LandscapeAdSkipper.Action.BACK, d.action);
        d = skipper.onActionFailed(LandscapeAdSkipper.Action.BACK, t + 950);
        assertNotNull(d);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.event.contains("系统返回动作未被接受"));
        d = skipper.onScan(ad(true), CFG, t + 1300);
        assertEquals(LandscapeAdSkipper.Action.WAIT, d.action);
        assertTrue(d.takeover);
    }

    @Test
    public void hiddenLandscapePlayerKeepsSourceAndCountdownWithPlayerUiTriggers() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        // Source confirmed in portrait before tapping 全屏观看.
        confirmSource(skipper, clean(false, 12), t);

        // Full-screen landscape hides title/episode and the activity name is
        // not recognized as a series page: clean landscape still keeps the
        // confirmed playback session alive.
        LandscapeAdSkipper.Snapshot hidden = new LandscapeAdSkipper.Snapshot();
        hidden.pkg = LandscapeAdSkipper.PHOENIX_PACKAGE;
        hidden.targetApp = true;
        hidden.landscape = true;
        LandscapeAdSkipper.Decision d = skipper.onScan(hidden, CFG, t + 4000);
        assertFalse(d.takeover);
        d = skipper.onScan(hidden, CFG, t + 9000);
        assertFalse(d.takeover);

        // 8s forced ad: countdown only, and a stale "全屏观看" node is still
        // reported. Landscape + fresh source + passive onset must trigger.
        LandscapeAdSkipper.Snapshot countdownAd = new LandscapeAdSkipper.Snapshot();
        countdownAd.pkg = LandscapeAdSkipper.PHOENIX_PACKAGE;
        countdownAd.targetApp = true;
        countdownAd.landscape = true;
        countdownAd.hasCountdown = true;
        countdownAd.countdownSeconds = 8;
        countdownAd.hasPlayerUi = true;
        d = skipper.onScan(countdownAd, CFG, t + 9500);
        assertEquals(LandscapeAdSkipper.Action.BACK, d.action);
        assertTrue(d.takeover);
        assertEquals(13, d.targetEpisode);
    }

    @Test
    public void singleFrameLandscapeEpisodeFlashDoesNotDropSource() {
        LandscapeAdSkipper skipper = new LandscapeAdSkipper();
        long t = 1000;
        confirmSource(skipper, clean(true, 652), t);

        // Next episode 653 flashes OSD for a single scan, then OSD hides again:
        LandscapeAdSkipper.Decision d = skipper.onScan(clean(true, 653), CFG, t + 1200);
        assertFalse(d.takeover);

        LandscapeAdSkipper.Snapshot hidden = new LandscapeAdSkipper.Snapshot();
        hidden.pkg = LandscapeAdSkipper.PHOENIX_PACKAGE;
        hidden.targetApp = true;
        hidden.landscape = true;
        hidden.seriesUi = true;
        d = skipper.onScan(hidden, CFG, t + 1600);
        assertFalse(d.takeover);

        // Ad after 653 must still have fresh source=653 -> target=654!
        d = skipper.onScan(ad(true), CFG, t + 2200);
        assertEquals(LandscapeAdSkipper.Action.BACK, d.action);
        assertEquals(654, d.targetEpisode);
    }
}
