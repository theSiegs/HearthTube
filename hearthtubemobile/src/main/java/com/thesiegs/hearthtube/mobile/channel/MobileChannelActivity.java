package com.thesiegs.hearthtube.mobile.channel;

import android.text.TextUtils;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.ChannelView;
import com.thesiegs.hearthtube.mobile.ui.GridActivity;
import com.thesiegs.hearthtube.mobile.ui.ViewTeardown;

/**
 * A channel's page: its picture, name and Subscribe ({@link ChannelHeader}) over its videos, playlists and so on, as the
 * shared {@link ChannelPresenter} loads them.
 *
 * The presenter holds one channel, as the TV has one channel page. A phone stacks pages (channel A, a video, channel B):
 * each page keeps which channel it is, and coming back to one whose channel the presenter no longer has loads it again.
 */
public class MobileChannelActivity extends GridActivity implements ChannelView {
    private ChannelPresenter mPresenter;
    private ChannelHeader mHeader;
    /** This page's channel; null until the presenter said (a page opened with its rows already loaded may not) */
    private String mChannelId;
    private Video mChannel;
    /**
     * In front (or still opening): a channel the presenter opens now is this page's. Behind another screen it isn't:
     * the presenter writes the next channel's rows here too (it has one view), and this page loads its own again on return.
     */
    private boolean mInFront = true;

    @Override
    protected void onGridReady() {
        mHeader = new ChannelHeader(this);
        setHeader(mHeader);

        mPresenter = ChannelPresenter.instance(this);
        mPresenter.setView(this);
        mPresenter.onViewInitialized();
        followPresenter(); // rows that were already loaded don't clear the page
    }

    @Override
    protected void onPause() {
        super.onPause();
        mInFront = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        mInFront = true;

        if (mPresenter == null || mPresenter.getView() == this) {
            return;
        }

        // Back from a page above that took the presenter over
        mPresenter.setView(this);

        if (mChannelId != null && !mChannelId.equals(mPresenter.getShownChannelId())) {
            mPresenter.setChannel(mChannel);
            mPresenter.openChannel(mChannelId);
        }
    }

    /** The presenter opened a channel on this page (the first one, or a channel's card on it): the header follows */
    private void followPresenter() {
        String shown = mPresenter.getShownChannelId();

        if (mChannelId != null && TextUtils.equals(mChannelId, shown)) {
            return;
        }

        if (shown == null && mChannelId != null) {
            return; // the presenter forgot it (a page above closed): this page still is mChannelId
        }

        mChannelId = shown;
        Video opener = mPresenter.getChannel();

        // A card kept from an earlier page is not this channel's
        if (opener != null && opener.channelId != null && shown != null && !shown.equals(opener.channelId)) {
            opener = null;
        }

        mChannel = opener;
        mHeader.bind(mChannelId, opener);
    }

    @Override
    protected void onVideoClicked(Video video) {
        mPresenter.onVideoItemClicked(video);
    }

    @Override
    protected void onVideoLongClicked(Video video) {
        mPresenter.onVideoItemLongClicked(video);
    }

    @Override
    protected void onScrollEnd(Video last) {
        mPresenter.onScrollEnd(last);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        ViewTeardown.destroyed(mPresenter, this);
    }

    /** Leaving by Back also forgets the channel, so the next one starts empty */
    @Override
    public void finish() {
        if (mPresenter != null && mPresenter.getView() == this) {
            mPresenter.onFinish();
        }
        super.finish();
    }

    @Override
    public void update(VideoGroup videoGroup) {
        if (mInFront && mHeader != null && mPresenter != null) {
            followPresenter();
        }
        showGroup(videoGroup);
    }

    @Override
    public void setPosition(int index) {
        scrollToPosition(index);
    }

    @Override
    public void showProgressBar(boolean show) {
        showProgress(show);
    }

    @Override
    public void clear() {
        clearGrid();

        if (mInFront && mHeader != null && mPresenter != null) {
            followPresenter();
        }
    }
}
