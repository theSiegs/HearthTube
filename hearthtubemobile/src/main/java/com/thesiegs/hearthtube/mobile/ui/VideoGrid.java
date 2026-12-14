package com.thesiegs.hearthtube.mobile.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;

/**
 * The phone's and tablet's list of videos, shared by every screen that shows some (home, search, a channel): cards in
 * as many columns as the width allows (one on a phone, more on a tablet or a phone turned sideways), row titles as
 * headers, a spinner, a message, and a nudge for the next page near the end. The presenters feed it {@link VideoGroup}s
 * exactly as they feed the TV's rows.
 */
public class VideoGrid extends FrameLayout {
    /** Columns by width: a 600dp tablet gets two, a 900dp one three */
    private static final int COLUMN_DP = 300;
    private static final int PAGE_AHEAD = 4;

    public interface Listener {
        void onClick(Video video);
        void onLongClick(Video video);
        /** Near the end of the list: {@code last} is its last video */
        void onScrollEnd(Video last);
    }

    /** The sub-pills of the section on show changed (or its picked row did) */
    public interface StripListener {
        void onStrip(java.util.List<VideoRows.Pill> pills, int selected);
    }

    /** The list scrolled: dy is the way it went (positive is down the list); atTop when it is back at its start */
    public interface ScrollWatcher {
        void onScrolled(int dy, boolean atTop);

        /** The list came to rest (the finger is off and a fling has run out) */
        default void onScrollIdle() {
        }
    }

    private final VideoRows mRows = new VideoRows();
    private StripListener mStripListener;
    private boolean mShelves;
    /** A set number of columns (a narrow pane, such as the player's Up next), else by the screen's width */
    private int mFixedColumns;
    private ScrollWatcher mScrollWatcher;
    private final VideoAdapter mAdapter;
    private final GridLayoutManager mLayout;
    private final RecyclerView mList;
    /** Pulling the list down at its start loads it again ({@link #setOnPullRefresh}); off where nothing is set */
    private final androidx.swiperefreshlayout.widget.SwipeRefreshLayout mPull;
    /** Stops the spinner when a pull brought nothing after a while */
    private final Runnable mPullTimeout;
    private final ProgressBar mProgress;
    private final TextView mMessage;
    private final TextView mAction;

    public VideoGrid(Context context, Listener listener) {
        super(context);

        mAdapter = new VideoAdapter(new VideoAdapter.Listener() {
            @Override
            public void onClick(Video video) {
                listener.onClick(video);
            }

            @Override
            public void onLongClick(Video video) {
                listener.onLongClick(video);
            }

            @Override
            public void onAuthorClick(Video video) {
                MediaServiceManager.chooseChannelPresenter(context, video);
            }

            @Override
            public void onMore(VideoRows.Shelf shelf) {
                mRows.expand(shelf.key);
                refresh();
                mList.scrollToPosition(0);
            }
        });

        mLayout = new GridLayoutManager(context, columns());
        mLayout.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return mAdapter.isFullWidth(position) ? mLayout.getSpanCount() : 1;
            }
        });

        mList = new RecyclerView(context);
        mList.setLayoutManager(mLayout);
        mList.setAdapter(mAdapter);
        // Lists change by pages and sections, not by single cards: no fades (as before), only the changed cards drawn
        mList.setItemAnimator(null);
        mList.setClipToPadding(false);
        mList.setPadding(dp(8), 0, dp(8), dp(16));
        mList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE && mScrollWatcher != null) {
                    mScrollWatcher.onScrollIdle();
                }
            }

            @Override
            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
                if (mScrollWatcher != null) {
                    mScrollWatcher.onScrolled(dy, !recyclerView.canScrollVertically(-1));
                }

                if (dy > 0 && mLayout.findLastVisibleItemPosition() >= mAdapter.getItemCount() - PAGE_AHEAD) {
                    Video last = mAdapter.lastVideo();
                    if (last != null) {
                        listener.onScrollEnd(last);
                    }
                }
            }
        });
        mPull = new androidx.swiperefreshlayout.widget.SwipeRefreshLayout(context);
        mPullTimeout = () -> mPull.setRefreshing(false);
        mPull.setEnabled(false);
        mPull.setColorSchemeColors(HearthLook.accent(context));
        mPull.addView(mList, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addView(mPull, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mProgress = new ProgressBar(context);
        mProgress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(HearthLook.accent(context)));
        mProgress.setVisibility(GONE);
        addView(mProgress, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        mMessage = new TextView(context);
        // The TV's empty-page card: the message on black at 55%
        mMessage.setTextColor(Color.WHITE);
        mMessage.setTextSize(16);
        mMessage.setGravity(Gravity.CENTER);
        mMessage.setPadding(dp(24), dp(24), dp(24), dp(24));
        HearthLook.emptyCard(mMessage);
        mMessage.setVisibility(GONE);
        LayoutParams messageParams = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        messageParams.setMargins(dp(24), 0, dp(24), 0);
        addView(mMessage, messageParams);

        mAction = new TextView(context);
        mAction.setTextSize(15);
        mAction.setPadding(dp(28), dp(12), dp(28), dp(12));
        HearthLook.glassButton(mAction);
        mAction.setVisibility(GONE);
        LayoutParams actionParams = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        actionParams.topMargin = dp(120);
        addView(mAction, actionParams);
    }

    /** Applies a group the way its action says (replace, append, remove...) */
    public void update(VideoGroup group) {
        stopRefreshing();
        showMessage(null);
        mRows.update(group);
        refresh();
    }

    public void clear() {
        stopRefreshing();
        mRows.clear();
        refresh();
    }

    /** What the list shows (the picked row with a strip, else everything), and the strip's pills */
    private void refresh() {
        boolean shelves = mShelves && !mRows.hasCircleStrip();
        // At the start of the list, something new above the first card shows (the list doesn't hold on to the old first)
        boolean atStart = !mList.canScrollVertically(-1);
        mAdapter.setItems(shelves ? mRows.shelves() : mRows.shown(mStripListener != null));

        if (atStart) {
            mList.scrollToPosition(0);
        }

        if (mStripListener != null) {
            // Shelves replace the sub-pills (channels' circles stay a strip)
            boolean strip = mRows.hasStrip() && !shelves;
            mStripListener.onStrip(strip ? mRows.pills() : java.util.Collections.emptyList(), mRows.selectedIndex());
        }
    }

    /** A section with several rows is shelves (larger cards that scroll sideways, "See more") instead of sub-pills */
    public void setShelves(boolean shelves) {
        mShelves = shelves;
    }

    /** Back from a row opened with "See more" to the shelves; false when none was open */
    public boolean collapse() {
        if (!mRows.collapse()) {
            return false;
        }

        refresh();
        mList.scrollToPosition(0);
        return true;
    }

    public void setStripListener(StripListener listener) {
        mStripListener = listener;
    }

    public void setScrollWatcher(ScrollWatcher watcher) {
        mScrollWatcher = watcher;
    }

    /** A sub-pill was picked: its row, from its start */
    public void selectRow(int index) {
        mRows.select(index);
        refresh();
        mList.scrollToPosition(0);
    }

    /** A channel left Subscriptions: its pill goes, and its videos from the other rows */
    public void removeChannel(Object tag, VideoRows.VideoMatcher channelVideos) {
        mRows.removeChannel(tag, channelVideos);
        refresh();
    }

    /** The header floats over the list: the list starts below it */
    public void setTopInset(int px) {
        if (mList.getPaddingTop() == px) {
            return;
        }

        boolean atStart = !mList.canScrollVertically(-1);
        // The pull's spinner comes out below the floating header, not under it
        mPull.setProgressViewOffset(false, px - dp(40), px + dp(24));
        mList.setPadding(mList.getPaddingLeft(), px, mList.getPaddingRight(), mList.getPaddingBottom());

        // The first card stays where it was unless told: at the start of the list it moves down below the header
        if (atStart) {
            mList.post(() -> mList.scrollToPosition(0));
        }
    }

    /** A floating bar over the bottom of the list (or the side rail over its start): the last card can scroll clear of it */
    public void setBottomInset(int px) {
        mList.setPadding(mList.getPaddingLeft(), mList.getPaddingTop(), mList.getPaddingRight(), dp(16) + px);
    }

    public void setStartInset(int px) {
        mList.setPaddingRelative(dp(8) + px, mList.getPaddingTop(), dp(8), mList.getPaddingBottom());
    }

    /** Back to the first card (a second tap on the shown destination) */
    public void scrollToTop() {
        mList.stopScroll();

        if (mLayout.findFirstVisibleItemPosition() > 12) { // a long way up: smooth scrolling would take seconds
            mList.scrollToPosition(0);
        } else {
            mList.smoothScrollToPosition(0);
        }
    }

    public boolean isEmpty() {
        return mAdapter.getItemCount() == 0;
    }

    public void showProgress(boolean show) {
        mProgress.setVisibility(show ? VISIBLE : GONE);
    }

    public boolean isProgressShowing() {
        return mProgress.getVisibility() == VISIBLE;
    }

    /**
     * Pulling down at the start of the list runs {@code refresh} (load the section again), as YouTube's lists do; its
     * spinner goes when the videos come (or after a while if none do). Null switches pulling off.
     */
    public void setOnPullRefresh(@Nullable Runnable refresh) {
        mPull.setEnabled(refresh != null);
        mPull.setOnRefreshListener(refresh == null ? null : () -> {
            refresh.run();
            // An earlier pull's fallback mustn't stop this one's spinner
            mPull.removeCallbacks(mPullTimeout);
            mPull.postDelayed(mPullTimeout, 10_000);
        });
    }

    private void stopRefreshing() {
        mPull.removeCallbacks(mPullTimeout);
        mPull.setRefreshing(false);
    }

    public void stopPullRefresh() {
        stopRefreshing();
    }

    /** Text over the list (an error, "nothing here"); null or empty hides it */
    public void showMessage(@Nullable CharSequence message) {
        showMessage(message, null, null);
    }

    /** Like {@link #showMessage(CharSequence)}, with a button under it (such as "Sign in") when there is something to do */
    public void showMessage(@Nullable CharSequence message, @Nullable CharSequence actionText, @Nullable Runnable action) {
        if (message != null && message.length() > 0) {
            stopRefreshing(); // an error or "nothing here" came instead of videos
        }
        mMessage.setText(message);
        mMessage.setVisibility(message != null && message.length() > 0 ? VISIBLE : GONE);

        boolean hasAction = message != null && message.length() > 0 && actionText != null && actionText.length() > 0 && action != null;
        mAction.setText(hasAction ? actionText : null);
        mAction.setOnClickListener(hasAction ? v -> action.run() : null);
        mAction.setVisibility(hasAction ? VISIBLE : GONE);
    }

    public void scrollToPosition(int position) {
        mList.scrollToPosition(Math.max(0, position));
    }

    public void scrollTo(Video video) {
        int at = mAdapter.indexOf(video);

        if (at >= 0) {
            mList.scrollToPosition(at);
        }
    }

    /** Turned sideways, or unfolded: the number of columns follows the width */
    public void onConfigurationChanged() {
        mLayout.setSpanCount(columns());
    }

    /** Always {@code columns} columns, whatever the screen's width (0: by the width again) */
    public void setFixedColumns(int columns) {
        mFixedColumns = columns;
        mLayout.setSpanCount(columns());
    }

    private int columns() {
        if (mFixedColumns > 0) {
            return mFixedColumns;
        }

        return Math.max(1, (int) (getResources().getConfiguration().screenWidthDp / (float) COLUMN_DP));
    }

    private int dp(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }
}
