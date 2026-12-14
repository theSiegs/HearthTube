package com.thesiegs.hearthtube.mobile.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListUpdateCallback;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** What the phone's list redraws when its items change, and who owns a drag that starts on a shelf */
public class VideoAdapterDiffTest {
    private static Video video(String id) {
        Video video = new Video();
        video.videoId = id;
        video.title = id;
        return video;
    }

    /** The adapter's notifications, as text: "insert 2+3", "change 0+1"... */
    private static List<String> updates(List<Object> before, List<Object> after) {
        List<String> out = new ArrayList<>();
        DiffUtil.calculateDiff(new VideoAdapter.ItemDiff(before, after), false).dispatchUpdatesTo(new ListUpdateCallback() {
            @Override
            public void onInserted(int position, int count) {
                out.add("insert " + position + "+" + count);
            }

            @Override
            public void onRemoved(int position, int count) {
                out.add("remove " + position + "+" + count);
            }

            @Override
            public void onMoved(int fromPosition, int toPosition) {
                out.add("move " + fromPosition + ">" + toPosition);
            }

            @Override
            public void onChanged(int position, int count, @Nullable Object payload) {
                out.add("change " + position + "+" + count);
            }
        });
        return out;
    }

    @Test
    public void aNextPageOnlyInsertsItsCardsAtTheEnd() {
        Video a = video("a");
        Video b = video("b");
        List<Object> before = Arrays.asList("Results", a, b);
        List<Object> after = Arrays.asList("Results", a, b, video("c"), video("d"));
        assertEquals(Arrays.asList("insert 3+2"), updates(before, after));
    }

    @Test
    public void theSameItemsAgainRedrawNothing() {
        Video a = video("a");
        assertEquals(new ArrayList<String>(), updates(Arrays.asList("Home", a), Arrays.asList("Home", a)));
    }

    @Test
    public void anEqualVideoThatIsAnotherObjectIsDrawnAgain() {
        assertEquals(Arrays.asList("change 0+1"), updates(Arrays.asList(video("a")), Arrays.asList(video("a"))));
    }

    @Test
    public void aShelfThatGotMoreVideosChangesInPlace() {
        Video a = video("a");
        VideoRows.Shelf before = new VideoRows.Shelf("k", "Music", Arrays.asList(a));
        VideoRows.Shelf after = new VideoRows.Shelf("k", "Music", Arrays.asList(a, video("b")));
        assertEquals(Arrays.asList("change 0+1"), updates(Arrays.asList(before), Arrays.asList(after)));
    }

    @Test
    public void aShelfRebuiltWithTheSameVideosIsTheSameShelf() {
        Video a = video("a");
        Video b = video("b");
        VideoRows.Shelf before = new VideoRows.Shelf("k", "Music", new ArrayList<>(Arrays.asList(a, b)));
        VideoRows.Shelf after = new VideoRows.Shelf("k", "Music", new ArrayList<>(Arrays.asList(a, b)));
        assertTrue(VideoAdapter.ItemDiff.sameShelf(before, after));
        assertEquals(new ArrayList<String>(), updates(Arrays.asList(before), Arrays.asList(after)));
    }

    @Test
    public void shelvesAreTheSameByTheirKeyNotTheirTitle() {
        VideoRows.Shelf one = new VideoRows.Shelf("k1", "Same", Arrays.asList(video("a")));
        VideoRows.Shelf two = new VideoRows.Shelf("k2", "Same", Arrays.asList(video("a")));
        assertFalse(VideoAdapter.ItemDiff.sameItem(one, two));
        assertFalse(VideoAdapter.ItemDiff.sameItem(one, "Same"));
    }

    @Test
    public void aDragMoreUpOrDownThanSidewaysIsThePages() {
        assertTrue(VideoAdapter.AxisLock.pageOwns(10, 30)); // 18 degrees off vertical
        assertFalse(VideoAdapter.AxisLock.pageOwns(30, 12)); // 22 degrees off level: the shelf's
        assertFalse(VideoAdapter.AxisLock.pageOwns(30, 30)); // a tie stays with the shelf the finger is on
    }
}
