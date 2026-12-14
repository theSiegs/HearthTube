package com.thesiegs.hearthtube.mobile.ui;

import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.thesiegs.hearthtube.mobile.R;
import com.thesiegs.hearthtube.mobile.channel.ChannelHeader;

/**
 * A screen that is a list of videos and nothing else (a channel, its uploads): the grid fills it, and the kid gate
 * applies (nothing YouTube lists signed out is shown to a kid). Subclasses connect it to their presenter.
 */
public abstract class GridActivity extends HearthActivity {
    private VideoGrid mGrid;
    private FrameLayout mRoot;
    /** Over the top of the list: the channel's header (if any) and the pills; it moves up as the list scrolls */
    private DragThroughLayout mTop;
    /** The header scrolls off with the list and comes back at its start; the pills stop under the slim bar */
    private final ScrollFollow mFollow = new ScrollFollow(ScrollFollow.UNTIL_TOP);
    @Nullable
    private ChannelHeader mHeader;

    /** The screen is up: attach to the presenter (setView, onViewInitialized) */
    protected abstract void onGridReady();

    protected abstract void onVideoClicked(Video video);

    protected abstract void onVideoLongClicked(Video video);

    protected abstract void onScrollEnd(Video last);

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        mRoot = root;
        mGrid = new VideoGrid(this, new VideoGrid.Listener() {
            @Override
            public void onClick(Video video) {
                onVideoClicked(video);
            }

            @Override
            public void onLongClick(Video video) {
                KidMenu.longPress(GridActivity.this, () -> onVideoLongClicked(video));
            }

            @Override
            public void onScrollEnd(Video last) {
                GridActivity.this.onScrollEnd(last);
            }
        });
        // The list fills the screen; what is over its top floats (the list starts below it), so nothing changes the
        // list's size while it scrolls and the cards don't jump under the finger
        root.addView(mGrid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mTop = new DragThroughLayout(this);
        mTop.setOrientation(LinearLayout.VERTICAL);
        mTop.setTarget(mGrid); // a drag up or down on the header scrolls the page
        // A channel has several shelves (Videos, Playlists, Live): pills to pick one, as on the home screen
        mTop.addView(new SubPillStrip(this, mGrid, null), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(mTop, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        mTop.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            mGrid.setTopInset(bottom - top);
            updateFollowRange();
        });
        mGrid.setScrollWatcher((dy, atTop) -> {
            if (mFollow.onScrolled(dy, atTop)) {
                applyFollow();
            }
        });
        setContentView(root);

        onGridReady();
    }

    /**
     * A channel's picture, name and Subscribe go above the pills. Scrolled down, its slim bar shows instead, and the
     * full header is back at the top of the list.
     */
    protected void setHeader(ChannelHeader header) {
        mHeader = header;
        int width = ViewGroup.LayoutParams.MATCH_PARENT;
        int height = ViewGroup.LayoutParams.WRAP_CONTENT;
        mTop.addView(header, 0, new LinearLayout.LayoutParams(width, height));

        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(width, height, Gravity.TOP);
        int margin = HearthLook.dp(this, 8);
        barParams.setMargins(margin, margin, margin, margin);
        View bar = header.getCompactBar();
        mRoot.addView(bar, barParams);
        bar.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> updateFollowRange());
        header.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> updateFollowRange());
    }

    /** How far the top can go up: the header's height, less the room the slim bar takes once it shows */
    private void updateFollowRange() {
        if (mHeader == null) {
            return;
        }

        View bar = mHeader.getCompactBar();
        FrameLayout.LayoutParams barParams = (FrameLayout.LayoutParams) bar.getLayoutParams();
        int barRoom = bar.getHeight() + barParams.topMargin + barParams.bottomMargin;
        int range = Math.max(0, mHeader.getHeight() - barRoom);

        if (range != mFollow.getRange()) {
            mFollow.setRange(range);
            applyFollow();
        }
    }

    private void applyFollow() {
        mTop.setTranslationY(-mFollow.getOffset());

        if (mHeader != null) {
            // The slim bar once the header has gone up behind it
            mHeader.setCollapsed(mFollow.getRange() > 0 && mFollow.getOffset() >= mFollow.getRange());
        }
    }

    @Nullable
    protected ChannelHeader getHeader() {
        return mHeader;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (mHeader != null) {
            mHeader.dispose();
        }
    }

    @Override
    protected void initDpi() {
    }

    @Override
    protected void initTheme() {
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        mGrid.onConfigurationChanged();
    }

    protected void showGroup(VideoGroup group) {
        if (KidGate.isClosed(this)) {
            mGrid.clear();
            mGrid.showMessage(getString(R.string.gated_title));
            return;
        }

        mGrid.update(group);

        if (mHeader != null) {
            mHeader.learn(group);
        }
    }

    protected void clearGrid() {
        mGrid.clear();

        mFollow.setOffset(0);
        applyFollow();
    }

    protected void showProgress(boolean show) {
        mGrid.showProgress(show);
    }

    protected void scrollToPosition(int position) {
        mGrid.scrollToPosition(position);

        if (position > 0) {
            // A jump down the list (back to where it was): the header is up, as if scrolled there
            mFollow.setOffset(mFollow.getRange());
            applyFollow();
        }
    }
}
