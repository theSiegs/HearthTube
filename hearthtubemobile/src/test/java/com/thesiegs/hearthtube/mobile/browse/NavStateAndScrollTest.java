package com.thesiegs.hearthtube.mobile.browse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.HearthSections;

import org.junit.Test;

public class NavStateAndScrollTest {
    @Test
    public void theStateSurvivesBeingSavedAndRead() {
        NavState state = new NavState();
        state.show(MediaGroup.TYPE_MUSIC);
        state.show(HearthSections.TYPE_WATCH_LATER);

        NavState back = NavState.decode(state.encode());

        assertEquals(HearthSections.TYPE_WATCH_LATER, back.section());
        assertEquals(MediaGroup.TYPE_MUSIC, back.remembered(Destination.HOME));
        assertEquals(HearthSections.TYPE_WATCH_LATER, back.remembered(Destination.LIBRARY));
        assertEquals(-1, back.remembered(Destination.SUBSCRIPTIONS));
    }

    @Test
    public void junkIsAnEmptyState() {
        for (String junk : new String[] {null, "", "x", "abc;HOME=1", ";;;"}) {
            NavState state = NavState.decode(junk);
            assertEquals(-1, state.section());
            assertEquals(-1, state.remembered(Destination.HOME));
        }
    }

    @Test
    public void partlyBrokenChipsKeepWhatCanBeRead() {
        NavState state = NavState.decode("5;HOME=1,NOPE=2,LIBRARY=x,SUBSCRIPTIONS=3");
        assertEquals(5, state.section());
        assertEquals(1, state.remembered(Destination.HOME));
        assertEquals(-1, state.remembered(Destination.LIBRARY));
        assertEquals(3, state.remembered(Destination.SUBSCRIPTIONS));
    }
}
