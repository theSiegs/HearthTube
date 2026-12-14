package com.thesiegs.hearthtube.mobile.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The bars and a channel's header move with the finger, and the floating top passes drags up or down to the list */
public class ScrollFollowTest {
    @Test
    public void theBarsGoWithTheFingerAndComeBackAsSoonAsTheListGoesUp() {
        ScrollFollow bars = new ScrollFollow(ScrollFollow.ANY_UP);
        bars.setRange(200);
        assertTrue(bars.onScrolled(30, false));
        assertEquals(30, bars.getOffset());
        bars.onScrolled(500, false);
        assertEquals(200, bars.getOffset()); // all gone, no further
        bars.onScrolled(-50, false);
        assertEquals(150, bars.getOffset()); // up a little: they come back a little
        assertEquals(0.75f, bars.getFraction(), 0.001f);
    }

    @Test
    public void whenTheListStopsTheBarsSettleWhicheverIsNearer() {
        ScrollFollow bars = new ScrollFollow(ScrollFollow.ANY_UP);
        bars.setRange(200);
        bars.onScrolled(120, false);
        assertEquals(200, bars.settleTarget());
        bars.onScrolled(-60, false);
        assertEquals(0, bars.settleTarget());
        bars.setOffset(0);
        assertEquals(0, bars.settleTarget()); // all there stays
    }

    @Test
    public void atTheTopOfTheListEverythingIsThere() {
        ScrollFollow bars = new ScrollFollow(ScrollFollow.ANY_UP);
        bars.setRange(200);
        bars.onScrolled(150, false);
        assertTrue(bars.onScrolled(10, true)); // overscroll at the top
        assertEquals(0, bars.getOffset());
    }

    @Test
    public void aRangeOfZeroKeepsThemInPlace() {
        ScrollFollow bars = new ScrollFollow(ScrollFollow.ANY_UP); // a tablet
        assertFalse(bars.onScrolled(500, false));
        assertEquals(0f, bars.getFraction(), 0f);
    }

    @Test
    public void aChannelsHeaderComesBackOnlyAtTheStartOfTheList() {
        ScrollFollow header = new ScrollFollow(ScrollFollow.UNTIL_TOP);
        header.setRange(300);
        header.onScrolled(1000, false);
        assertEquals(300, header.getOffset());
        header.onScrolled(-600, false); // still 400 px down the list
        assertEquals(300, header.getOffset());
        header.onScrolled(-250, false); // 150 px down: half of it shows
        assertEquals(150, header.getOffset());
        header.onScrolled(-150, true);
        assertEquals(0, header.getOffset());
    }

    @Test
    public void aJumpDownTheListPutsTheHeaderUp() {
        ScrollFollow header = new ScrollFollow(ScrollFollow.UNTIL_TOP);
        header.setRange(300);
        header.setOffset(300);
        header.onScrolled(-100, false); // a little up from far down the list: it stays up
        assertEquals(300, header.getOffset());
    }

    @Test
    public void onlyADragMoreUpOrDownThanSidewaysGoesToTheList() {
        assertTrue(DragThroughLayout.isVerticalDrag(5, 30, 21));
        assertFalse(DragThroughLayout.isVerticalDrag(40, 30, 21)); // the pills' sideways scroll
        assertFalse(DragThroughLayout.isVerticalDrag(0, 15, 21)); // within the touch slop: still a tap
    }
}
