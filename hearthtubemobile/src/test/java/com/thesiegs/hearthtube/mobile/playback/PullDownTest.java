package com.thesiegs.hearthtube.mobile.playback;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Dragging the video down takes it to the small window the way YouTube's player goes */
public class PullDownTest {
    private static final int SLOP = 21;
    private static final int MIN_FLING = 131;

    @Test
    public void aDragMostlyDownStartsThePull() {
        assertTrue(MobilePlaybackActivity.isPullDown(10, 40, SLOP));
        assertFalse(MobilePlaybackActivity.isPullDown(30, 40, SLOP)); // too sideways: a seek drag, not a pull
        assertFalse(MobilePlaybackActivity.isPullDown(0, 15, SLOP)); // still a tap
        assertFalse(MobilePlaybackActivity.isPullDown(0, -60, SLOP)); // up
    }

    @Test
    public void farEnoughOrFlungGoesToTheSmallWindow() {
        assertTrue(MobilePlaybackActivity.pullDownDone(6 * SLOP + 1, 0, SLOP, MIN_FLING));
        assertTrue(MobilePlaybackActivity.pullDownDone(60, 3 * MIN_FLING + 1, SLOP, MIN_FLING)); // a short flick
        assertFalse(MobilePlaybackActivity.pullDownDone(60, 100, SLOP, MIN_FLING)); // let go early: back up
        assertFalse(MobilePlaybackActivity.pullDownDone(300, -500, SLOP, MIN_FLING)); // pushed back up before letting go
    }
}
