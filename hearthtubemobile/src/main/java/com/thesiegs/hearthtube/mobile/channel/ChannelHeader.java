package com.thesiegs.hearthtube.mobile.channel;

import com.thesiegs.hearthtube.mobile.ui.Images;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.utils.ParentGate;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import com.liskovsoft.youtubeapi.service.YouTubeSignInService;
import com.thesiegs.hearthtube.mobile.R;
import com.thesiegs.hearthtube.mobile.ui.HearthLook;

import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;

/**
 * The top of a channel's page: its picture, its name, how many subscribe (not on a kid's phone) and a Subscribe button
 * that says whether this account is subscribed. Scrolled down, the page shows {@link #getCompactBar()} instead: a small
 * picture, the name and a small Subscribe button, so Subscribe is always on the screen.
 *
 * What it shows comes from the card or video that opened the page, then from the details (metadata) of one of the
 * channel's own videos: YouTube's channel response has rows of cards only, no header. A kid subscribes and unsubscribes
 * on their own, as on the TV; unsubscribing asks first, for everyone.
 */
public class ChannelHeader extends LinearLayout {
    private final boolean mKid;
    private final boolean mWide;
    private final ImageView mAvatar;
    private final TextView mName;
    private final TextView mInfo;
    private final TextView mSubscribe;
    private final LinearLayout mCompact;
    private final ImageView mCompactAvatar;
    private final TextView mCompactName;
    private final TextView mCompactSubscribe;
    private final MediaItemService mService = YouTubeServiceManager.instance().getMediaItemService();

    @Nullable
    private String mChannelId;
    @Nullable
    private String mTitle;
    @Nullable
    private String mAvatarUrl;
    @Nullable
    private String mSubscribers;
    /** Null until YouTube said (a channel's details, or the subscriptions it came from) */
    @Nullable
    private Boolean mSubscribed;
    private boolean mBusy;
    /** One video's details are asked for at a time, and only until a set of them gave the subscribed state */
    private boolean mDetailsAsked;
    /** Pressed Subscribe before the state was known: it subscribes once the details are in */
    private boolean mSubscribeWhenKnown;
    private Disposable mDetailsAction;
    private Disposable mSubscribeAction;

    public ChannelHeader(Context context) {
        super(context);
        mKid = ParentGate.isKidsProfile(context);
        mWide = getResources().getConfiguration().screenWidthDp >= 600;

        setOrientation(VERTICAL);
        setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        int avatarSize = dp(mWide ? 80 : 64);
        mAvatar = avatar(context, avatarSize);
        row.addView(mAvatar, new LayoutParams(avatarSize, avatarSize));

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(VERTICAL);
        text.setPadding(dp(14), 0, dp(8), 0);
        mName = new TextView(context);
        mName.setTextSize(20);
        mName.setTypeface(HearthLook.medium());
        mName.setTextColor(Color.WHITE);
        mName.setMaxLines(2);
        mName.setEllipsize(TextUtils.TruncateAt.END);
        HearthLook.textShadow(mName);
        text.addView(mName);
        mInfo = new TextView(context);
        mInfo.setTextSize(13);
        mInfo.setTextColor(0xFFCCCCCC);
        mInfo.setSingleLine(true);
        mInfo.setVisibility(GONE);
        HearthLook.textShadow(mInfo);
        text.addView(mInfo);
        row.addView(text, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        mSubscribe = subscribeButton(context, 15, dp(20), dp(10));
        mSubscribe.setMinHeight(dp(44));

        if (mWide) {
            // A tablet or a phone on its side: one row, the button at its end
            row.addView(mSubscribe, new LayoutParams(dp(180), ViewGroup.LayoutParams.WRAP_CONTENT));
            addView(row);
        } else {
            addView(row);
            LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(14);
            addView(mSubscribe, params);
        }

        // The slim bar for a page scrolled down
        mCompact = new LinearLayout(context);
        mCompact.setOrientation(HORIZONTAL);
        mCompact.setGravity(Gravity.CENTER_VERTICAL);
        mCompact.setPadding(dp(12), dp(8), dp(12), dp(8));
        // Invisible rather than gone: the page measures it before it shows
        mCompact.setVisibility(INVISIBLE);
        HearthLook.glassBar(mCompact);
        mCompactAvatar = avatar(context, dp(32));
        mCompact.addView(mCompactAvatar, new LayoutParams(dp(32), dp(32)));
        mCompactName = new TextView(context);
        mCompactName.setTextSize(15);
        mCompactName.setTypeface(HearthLook.medium());
        mCompactName.setTextColor(Color.WHITE);
        mCompactName.setSingleLine(true);
        mCompactName.setEllipsize(TextUtils.TruncateAt.END);
        mCompactName.setPadding(dp(10), 0, dp(8), 0);
        mCompact.addView(mCompactName, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        mCompactSubscribe = subscribeButton(context, 13, dp(14), dp(6));
        mCompactSubscribe.setMinHeight(dp(36));
        mCompact.addView(mCompactSubscribe, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        refresh();
    }

    /** The slim bar that stands in for the header while the page is scrolled down; the page puts it on top */
    public View getCompactBar() {
        return mCompact;
    }

    /** The page is scrolled down (the slim bar shows) or back at its top (the full header shows) */
    public void setCollapsed(boolean collapsed) {
        // The header itself stays (it has scrolled up out of sight): hiding it would change the list's size mid-scroll
        boolean show = collapsed && mTitle != null;

        if (show == (mCompact.getVisibility() == VISIBLE)) {
            return;
        }

        mCompact.animate().cancel();

        if (show) {
            mCompact.setAlpha(0f);
            mCompact.setVisibility(VISIBLE);
            mCompact.animate().alpha(1f).setDuration(120).start();
        } else {
            mCompact.setAlpha(1f);
            mCompact.setVisibility(INVISIBLE);
        }
    }

    /**
     * A channel's page opens: what the card or video that opened it says. A video (the watch page's) has the
     * channel's details to ask for straight away.
     */
    public void bind(@Nullable String channelId, @Nullable Video opener) {
        dispose();
        mChannelId = channelId;
        mTitle = null;
        mAvatarUrl = null;
        mSubscribers = null;
        mSubscribed = null;
        mBusy = false;
        mDetailsAsked = false;
        mSubscribeWhenKnown = false;

        if (opener != null) {
            if (opener.isChannel() || !opener.hasVideo()) {
                // A channel's card (search, a circle): its title is the name and its picture the channel's
                mTitle = opener.getTitle() != null ? opener.getTitle() : opener.getAuthor();
                mAvatarUrl = opener.getCardImageUrl();
            } else {
                mTitle = opener.getAuthor();
            }

            if (mChannelId == null) {
                mChannelId = opener.channelId;
            }

            if (opener.isSubscribed || opener.belongsToSubscriptions() || opener.belongsToChannelUploads()) {
                mSubscribed = true;
            }

            if (opener.hasVideo() && (mChannelId == null || mChannelId.equals(opener.channelId))) {
                askDetails(opener);
            }
        }

        refresh();
    }

    /** Rows of the page came in: until the details are in, one of the channel's own videos is asked about */
    public void learn(@Nullable VideoGroup group) {
        if (mDetailsAsked || group == null || group.getVideos() == null) {
            return;
        }

        for (Video video : group.getVideos()) {
            if (video != null && video.hasVideo() && !video.isShorts && isOwn(video)) {
                askDetails(video);
                return;
            }
        }
    }

    private boolean isOwn(Video video) {
        if (mChannelId != null && video.channelId != null) {
            return mChannelId.equals(video.channelId);
        }

        String author = video.getAuthor();
        return mTitle != null && author != null && mTitle.trim().equalsIgnoreCase(author.trim());
    }

    private void askDetails(Video video) {
        mDetailsAsked = true;
        RxHelper.disposeActions(mDetailsAction);

        Observable<MediaItemMetadata> details = video.mediaItem != null ? mService.getMetadataObserve(video.mediaItem)
                : mService.getMetadataObserve(video.videoId, video.getPlaylistId(), video.playlistIndex, video.playlistParams);

        mDetailsAction = RxHelper.execute(details, metadata -> post(() -> onDetails(metadata)),
                error -> post(() -> {
                    mDetailsAsked = false; // another video may tell
                    mSubscribeWhenKnown = false;
                }));
    }

    private void onDetails(@Nullable MediaItemMetadata metadata) {
        if (metadata == null) {
            return;
        }

        // A collaboration's details are another channel's
        if (mChannelId != null && metadata.getChannelId() != null && !mChannelId.equals(metadata.getChannelId())) {
            mDetailsAsked = false;
            return;
        }

        if (mChannelId == null) {
            mChannelId = metadata.getChannelId();
        }

        if (!TextUtils.isEmpty(metadata.getAuthor())) {
            mTitle = metadata.getAuthor();
        }

        if (!TextUtils.isEmpty(metadata.getAuthorImageUrl())) {
            mAvatarUrl = metadata.getAuthorImageUrl();
        }

        mSubscribers = metadata.getSubscriberCount();
        mSubscribed = metadata.isSubscribed();
        refresh();

        if (mSubscribeWhenKnown) {
            mSubscribeWhenKnown = false;

            if (!mSubscribed) {
                setSubscribed(true);
            }
        }
    }

    private void onSubscribeClicked() {
        if (mBusy || mChannelId == null) {
            if (mChannelId == null) {
                MessageHelpers.showMessage(getContext(), com.liskovsoft.smartyoutubetv2.common.R.string.wait_data_loading);
            }
            return;
        }

        if (mSubscribed == null) {
            // Not known yet: the details tell, then it subscribes if it isn't
            mSubscribeWhenKnown = true;
            MessageHelpers.showMessage(getContext(), com.liskovsoft.smartyoutubetv2.common.R.string.wait_data_loading);
            return;
        }

        if (!mSubscribed) {
            setSubscribed(true);
            return;
        }

        // A stray tap doesn't unsubscribe
        new AlertDialog.Builder(getContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setMessage(getContext().getString(R.string.channel_unsubscribe_confirm, mTitle != null ? mTitle : ""))
                .setPositiveButton(R.string.channel_unsubscribe, (dialog, which) -> setSubscribed(false))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Asks YouTube; the button follows its answer (a supervised account may be refused) */
    private void setSubscribed(boolean subscribe) {
        mBusy = true;
        refresh();

        Observable<Void> call = subscribe ? mService.subscribeObserve(mChannelId) : mService.unsubscribeObserve(mChannelId);
        mSubscribeAction = RxHelper.execute(call, null,
                error -> post(() -> {
                    mBusy = false;
                    refresh();
                    MessageHelpers.showMessage(getContext(), subscribe ? com.liskovsoft.smartyoutubetv2.common.R.string.subscribe_failed
                            : com.liskovsoft.smartyoutubetv2.common.R.string.unsubscribe_failed);
                }),
                () -> post(() -> {
                    mBusy = false;
                    mSubscribed = subscribe;
                    refresh();
                }));
    }

    private void refresh() {
        mName.setText(mTitle != null ? mTitle : "");
        mCompactName.setText(mTitle != null ? mTitle : "");

        // How many subscribe: not on a kid's phone (a number to chase)
        String info = !mKid && !TextUtils.isEmpty(mSubscribers) ? mSubscribers : null;
        mInfo.setText(info);
        mInfo.setVisibility(info != null ? VISIBLE : GONE);

        loadAvatar(mAvatar);
        loadAvatar(mCompactAvatar);

        // Signed out nobody can subscribe (a kid's page is closed then anyway)
        boolean canSubscribe = YouTubeSignInService.instance().isSigned();
        styleSubscribe(mSubscribe, canSubscribe);
        styleSubscribe(mCompactSubscribe, canSubscribe);
    }

    private void styleSubscribe(TextView button, boolean show) {
        button.setVisibility(show ? VISIBLE : GONE);
        boolean subscribed = Boolean.TRUE.equals(mSubscribed);
        button.setText(subscribed ? R.string.channel_subscribed : R.string.player_subscribe);
        // Not subscribed: white, the page's main action. Subscribed: dark glass, done
        HearthLook.chip(button, !subscribed);
        button.setAlpha(mBusy ? 0.5f : 1f);
        button.setEnabled(!mBusy);
    }

    private void loadAvatar(ImageView view) {
        Object shown = view.getTag();

        if (TextUtils.equals((String) shown, mAvatarUrl)) {
            return;
        }

        if (!Images.canLoad(view)) {
            return; // the page closed
        }

        view.setTag(mAvatarUrl);

        if (mAvatarUrl == null) {
            Glide.with(view).clear(view);
        } else {
            Glide.with(view).load(mAvatarUrl).apply(RequestOptions.circleCropTransform()).into(view);
        }
    }

    private ImageView avatar(Context context, int size) {
        ImageView image = new ImageView(context);
        // A faint circle while there is no picture yet
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(HearthLook.GLASS);
        circle.setStroke(Math.max(1, dp(1)), HearthLook.GLASS_OUTLINE);
        image.setBackground(circle);
        image.setLayoutParams(new FrameLayout.LayoutParams(size, size));
        return image;
    }

    private TextView subscribeButton(Context context, int textSp, int padH, int padV) {
        TextView button = new TextView(context);
        button.setTextSize(textSp);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setPadding(padH, padV, padH, padV);
        button.setOnClickListener(v -> onSubscribeClicked());
        return button;
    }

    public void dispose() {
        RxHelper.disposeActions(mDetailsAction, mSubscribeAction);
    }

    private int dp(int dp) {
        return HearthLook.dp(getContext(), dp);
    }
}
