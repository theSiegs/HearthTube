package com.thesiegs.hearthtube.mobile.playback;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.trackselection.AdaptiveTrackSelection;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.ui.PlayerControlView;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.controller.ExoPlayerController;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.ExoPlayerInitializer;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.SubtitleManager;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.versions.renderer.CustomOverridesRenderersFactory;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.versions.selector.RestoreTrackSelector;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;

import java.io.InputStream;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.ReportPresenter;
import java.util.ArrayList;
import com.thesiegs.hearthtube.mobile.R;
import com.thesiegs.hearthtube.mobile.ui.HearthLook;
import com.thesiegs.hearthtube.mobile.ui.ViewTeardown;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * HearthTube Mobile's player: ExoPlayer's own touch controls over the same engine ({@link ExoPlayerController}) and
 * the same {@link PlaybackPresenter} the TV uses, so every kids rule (blocked words, no Shorts, signed-in playback
 * only, the allowance) applies before a frame plays. Upright, a watch page sits under the video ({@link WatchPanel}:
 * title, channel, buttons, Up next for adults); a phone turned sideways shows the video alone; a tablet turned sideways
 * puts Up next beside it. For adults the video shrinks into a small window over other screens (picture-in-picture):
 * swiped down, or on leaving the app while it plays. Chat and storyboards have no phone version yet.
 */
public class MobilePlaybackActivity extends MotherActivity implements PlaybackView {
    private static final int ID_QUALITY = com.liskovsoft.smartyoutubetv2.common.R.id.lb_control_high_quality;
    private static final int ID_CAPTIONS = com.liskovsoft.smartyoutubetv2.common.R.id.lb_control_closed_captioning;
    private static final int ID_SPEED = com.liskovsoft.smartyoutubetv2.common.R.id.action_video_speed;
    private static final int ID_REPEAT = com.liskovsoft.smartyoutubetv2.common.R.id.action_repeat;
    private static final int ID_SUBSCRIBE = com.liskovsoft.smartyoutubetv2.common.R.id.action_subscribe;
    private static final int ID_LIKE = com.liskovsoft.smartyoutubetv2.common.R.id.action_thumbs_up;
    private static final int ID_DISLIKE = com.liskovsoft.smartyoutubetv2.common.R.id.action_thumbs_down;
    private static final int ID_SAVE = com.liskovsoft.smartyoutubetv2.common.R.id.action_playlist_add;
    private static final int ID_SHARE = com.liskovsoft.smartyoutubetv2.common.R.id.action_share;
    private static final int ID_QUEUE = com.liskovsoft.smartyoutubetv2.common.R.id.action_playback_queue;
    private static final int ID_FIT = 1;
    private static final int ID_CHAPTERS = 2;
    /** Two taps this close are a double tap; after one, more taps keep seeking while they come this fast */
    private static final long DOUBLE_TAP_MS = 300;
    private static final long KEEP_SEEKING_MS = 700;
    private static final long SEEK_STEP_MS = 10_000;

    private final Map<Integer, Integer> mButtonStates = new HashMap<>();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mSingleTap = this::toggleControls;
    private final Runnable mHideSeekText = this::hideSeekText;
    private TextView mSeekText;
    private com.google.android.exoplayer2.ui.SubtitleView mSubtitleView;
    private SubtitleManager mSubtitleManager;
    private float mDownX;
    private float mDownY;
    private long mDownAt;
    private long mLastTapAt;
    private long mSeekingUntil;
    private long mSeekedMs;
    private List<SeekBarSegment> mSegments;
    private int mSegmentTries;
    private List<Video> mChapters;

    private PlaybackPresenter mPresenter;
    private ExoPlayerController mEngine;
    private ExoPlayerInitializer mInitializer;
    private SimpleExoPlayer mPlayer;
    private com.google.android.exoplayer2.ui.PlayerView mPlayerView;
    private TextView mTitle;
    private PlayerActions mActions;
    private LinearLayout mTop;
    private ProgressBar mProgress;
    private boolean mEngineBlocked;
    private boolean mControlsShown;
    private boolean mFinishing;
    private boolean mNoisyRegistered;
    /** The video and what floats over it (controls, captions, spinner): 16:9 above or beside the watch page */
    private AspectFrame mStage;
    private LinearLayout mFrame;
    private WatchPanel mPanel;
    /** Upright: under the video, the page (title, channel, buttons) floats over Up next and scrolls off with it */
    private FrameLayout mBelow;
    private com.thesiegs.hearthtube.mobile.ui.DragThroughLayout mPageTop;
    private final com.thesiegs.hearthtube.mobile.ui.ScrollFollow mPageFollow =
            new com.thesiegs.hearthtube.mobile.ui.ScrollFollow(com.thesiegs.hearthtube.mobile.ui.ScrollFollow.UNTIL_TOP);
    /** A drag down on the video (to the small window) is under way: the page follows the finger */
    private boolean mPullingDown;
    private android.view.VelocityTracker mVelocity;
    private boolean mKids;
    private int mMode = -1;
    private static final int MODE_STACK = 0; // upright: the video, the page under it
    private static final int MODE_FULL = 1; // a phone sideways: the video alone
    private static final int MODE_SIDE = 2; // a tablet sideways: the video and the page, Up next beside them
    private static final int MODE_PIP = 3; // the small window
    private static final String ACTION_PIP_TOGGLE = "com.thesiegs.hearthtube.mobile.PIP_TOGGLE";
    /** The player in the small window, if one is: a video opened meanwhile closes it (one player at a time) */
    private static java.lang.ref.WeakReference<MobilePlaybackActivity> sPip;
    private final BroadcastReceiver mPipToggle = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (mEngine != null) {
                mEngine.setPlayWhenReady(!mEngine.getPlayWhenReady());
            }
        }
    };
    private final com.google.android.exoplayer2.Player.EventListener mPlayState = new com.google.android.exoplayer2.Player.EventListener() {
        @Override
        public void onPlayerStateChanged(boolean playWhenReady, int playbackState) {
            updatePip();
        }
    };
    /** Headphones unplugged (or a Bluetooth speaker gone): pause instead of playing on through the phone's speaker */
    private final BroadcastReceiver mBecomingNoisy = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (mPlayer != null && mEngine != null) {
                mEngine.setPlayWhenReady(false);
            }
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        mKids = com.liskovsoft.smartyoutubetv2.common.utils.ParentGate.isKidsProfile(this);

        // A video opened while another plays in the small window: that one closes, this one plays
        MobilePlaybackActivity pip = sPip != null ? sPip.get() : null;
        if (pip != null && pip != this && !pip.isFinishing()) {
            if (pip.mEngine != null) {
                pip.mEngine.setPlayWhenReady(false);
            }
            pip.finishReally();
        }
        sPip = null;

        setContentView(createContent());
        applyLayout();
        // ContextCompat: the flag only exists from Android 13; on 12 it keeps the receiver private another way
        androidx.core.content.ContextCompat.registerReceiver(this, mPipToggle, new IntentFilter(ACTION_PIP_TOGGLE),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);

        mInitializer = new ExoPlayerInitializer(this);
        mPresenter = PlaybackPresenter.instance(this);
        mEngine = new ExoPlayerController(this, mPresenter); // before setView: the presenter asks for the video at once
        mPresenter.setView(this);
        mPresenter.onViewInitialized();
    }

    /** A phone's and tablet's own density: the TV's fixed-width scaling would make everything too big or small */
    @Override
    protected void initDpi() {
    }

    @Override
    protected void initTheme() {
    }

    /** A swipe near the left edge is the player's own (seeking, the system's back gesture), not the TV app's slide-to-close */
    @Override
    protected void initEdgeSlide() {
    }

    private View createContent() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        mFrame = new LinearLayout(this);
        root.addView(mFrame, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout outer = root;
        root = mStage = new AspectFrame(this);
        mStage.setBackgroundColor(Color.BLACK);

        mPlayerView = new com.google.android.exoplayer2.ui.PlayerView(this);
        mPlayerView.setControllerAutoShow(true);
        mPlayerView.setShowBuffering(com.google.android.exoplayer2.ui.PlayerView.SHOW_BUFFERING_NEVER);
        mPlayerView.setControllerVisibilityListener((PlayerControlView.VisibilityListener) visibility -> {
            mControlsShown = visibility == View.VISIBLE;
            mTop.setVisibility(visibility);
            if (mPresenter != null) {
                mPresenter.onControlsShown(mControlsShown);
            }
        });
        root.addView(mPlayerView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mPlayerView.setOnTouchListener(this::onPlayerTouch);

        mSubtitleView = new com.google.android.exoplayer2.ui.SubtitleView(this);
        mSubtitleView.setClickable(false);
        mSubtitleView.setFocusable(false);
        root.addView(mSubtitleView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mSeekText = new TextView(this);
        mSeekText.setTextColor(Color.WHITE);
        mSeekText.setTextSize(22);
        mSeekText.setVisibility(View.GONE);
        HearthLook.textShadow(mSeekText);
        root.addView(mSeekText, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        mTitle = new TextView(this);
        mTitle.setTextColor(Color.WHITE);
        mTitle.setTextSize(16);
        mTitle.setMaxLines(2);
        mTitle.setBackgroundColor(0x66000000);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        mTitle.setPadding(pad, pad, pad, pad);
        mActions = new PlayerActions(this);
        addActions();
        mTop = new LinearLayout(this);
        mTop.setOrientation(LinearLayout.VERTICAL);
        mTop.addView(mTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mTop.addView(mActions.view(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(mTop, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // The accent (Hearth's) on the seek bar and the spinner; the video stays on black
        int accent = HearthLook.accent(this);
        android.view.View timeBar = mPlayerView.findViewById(com.google.android.exoplayer2.ui.R.id.exo_progress);
        if (timeBar instanceof com.google.android.exoplayer2.ui.DefaultTimeBar) {
            ((com.google.android.exoplayer2.ui.DefaultTimeBar) timeBar).setPlayedColor(accent);
            ((com.google.android.exoplayer2.ui.DefaultTimeBar) timeBar).setScrubberColor(accent);
        }
        HearthLook.textShadow(mTitle);

        mProgress = new ProgressBar(this);
        mProgress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));
        root.addView(mProgress, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        mPanel = new WatchPanel(this, !mKids, new WatchPanel.Listener() {
            @Override
            public void onSuggestionClick(Video video) {
                mPresenter.onSuggestionItemClicked(video);
            }

            @Override
            public void onSuggestionLongClick(Video video) {
                mPresenter.onSuggestionItemLongClicked(video);
            }

            @Override
            public void onSuggestionScrollEnd(Video last) {
                mPresenter.onScrollEnd(last);
            }
        });

        // The whole page scrolls as one under the video, as on YouTube: the details float over the top of Up next, which
        // starts below them, and they go up with its first scroll (and come back at its start)
        mBelow = new FrameLayout(this);
        mPageTop = new com.thesiegs.hearthtube.mobile.ui.DragThroughLayout(this);
        mPageTop.setOrientation(LinearLayout.VERTICAL);
        mPageTop.setTarget(mPanel.upNext());
        mPageTop.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (mMode == MODE_STACK) {
                mPanel.upNext().setTopInset(bottom - top);
                mPageFollow.setRange(bottom - top);
                mPageTop.setTranslationY(-mPageFollow.getOffset());
            }
        });
        mPanel.upNext().setScrollWatcher((dy, atTop) -> {
            if (mMode == MODE_STACK && mPageFollow.onScrolled(dy, atTop)) {
                mPageTop.setTranslationY(-mPageFollow.getOffset());
            }
        });

        return outer;
    }

    /** The screen's arrangement for its shape now (see the MODE_ constants); rebuilt only when that changes */
    private void applyLayout() {
        Configuration config = getResources().getConfiguration();
        boolean landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE;
        int mode = isInPictureInPictureMode() ? MODE_PIP
                : !landscape ? MODE_STACK
                : config.smallestScreenWidthDp >= 600 && mPanel.hasUpNext() ? MODE_SIDE
                : MODE_FULL;

        if (mode == mMode) {
            return;
        }

        mMode = mode;
        detach(mStage);
        detach(mPanel.details());
        detach(mPanel.upNext());
        detach(mPageTop);
        mBelow.removeAllViews();
        mPageFollow.setOffset(0);
        mPageTop.setTranslationY(0);
        mPanel.upNext().setTopInset(0);
        detach(mActions.view());
        mFrame.removeAllViews();
        int match = ViewGroup.LayoutParams.MATCH_PARENT;
        int wrap = ViewGroup.LayoutParams.WRAP_CONTENT;

        // The buttons: on the page when it shows, else over the video under its title
        boolean page = mode == MODE_STACK || mode == MODE_SIDE;
        if (page) {
            mPanel.actionsSlot().addView(mActions.view(), new LinearLayout.LayoutParams(match, wrap));
        } else {
            mTop.addView(mActions.view(), new LinearLayout.LayoutParams(match, wrap));
        }
        mTitle.setVisibility(page ? View.GONE : View.VISIBLE); // the page has it
        mStage.setAspect(page);

        if (mode == MODE_STACK) {
            mFrame.setOrientation(LinearLayout.VERTICAL);
            mFrame.addView(mStage, new LinearLayout.LayoutParams(match, wrap));
            mBelow.addView(mPanel.upNext(), new FrameLayout.LayoutParams(match, match));
            mPageTop.addView(mPanel.details(), new LinearLayout.LayoutParams(match, wrap));
            mBelow.addView(mPageTop, new FrameLayout.LayoutParams(match, wrap, Gravity.TOP));
            mFrame.addView(mBelow, new LinearLayout.LayoutParams(match, 0, 1));
        } else if (mode == MODE_SIDE) {
            mFrame.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.addView(mStage, new LinearLayout.LayoutParams(match, wrap));
            left.addView(mPanel.details(), new LinearLayout.LayoutParams(match, wrap));
            mFrame.addView(left, new LinearLayout.LayoutParams(0, match, 2));
            mFrame.addView(mPanel.upNext(), new LinearLayout.LayoutParams(0, match, 1));
        } else {
            mFrame.addView(mStage, new LinearLayout.LayoutParams(match, match));
        }

        if (mode == MODE_PIP) {
            showControls(false);
        }

        // The small window has its own play/pause button: a pause there mustn't bring up the full controls in it
        mPlayerView.setUseController(mode != MODE_PIP);

        hideSystemBarsInLandscape();
    }

    private static void detach(View view) {
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    // The small window (adults only)

    private boolean canPip() {
        return !mKids && getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    /** Leaving the app while a video plays takes it along in the small window; its button plays or pauses */
    private void updatePip() {
        if (!canPip() || isFinishing()) {
            return;
        }

        boolean playing = mEngine != null && mEngine.getPlayWhenReady();
        android.app.PendingIntent toggle = android.app.PendingIntent.getBroadcast(this, 0,
                new Intent(ACTION_PIP_TOGGLE).setPackage(getPackageName()), android.app.PendingIntent.FLAG_IMMUTABLE);
        String label = getString(playing ? R.string.pip_pause : R.string.pip_play);
        android.app.RemoteAction action = new android.app.RemoteAction(
                android.graphics.drawable.Icon.createWithResource(this, playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play),
                label, label, toggle);

        try {
            setPictureInPictureParams(new android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(new android.util.Rational(16, 9))
                    .setAutoEnterEnabled(playing)
                    .setActions(java.util.Collections.singletonList(action))
                    .build());
        } catch (IllegalStateException | IllegalArgumentException e) {
            // Not offered here after all
        }
    }

    private void enterPip() {
        if (!canPip() || isInPictureInPictureMode()) {
            return;
        }

        updatePip();

        try {
            enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(new android.util.Rational(16, 9)).build());
        } catch (IllegalStateException e) {
            // Not offered here after all
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPip, Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPip, newConfig);
        sPip = inPip ? new java.lang.ref.WeakReference<>(this) : null;
        applyLayout();

        // The small window's X: it was stopped there, so it closes (back to full size, it is resumed instead)
        if (!inPip && getLifecycle().getCurrentState() == androidx.lifecycle.Lifecycle.State.CREATED) {
            finishReally();
        }
    }

    /**
     * The buttons under the title. Each runs the TV's own code through the presenter (its dialogs are the shared
     * ones), so the rules are the same: what is for signed-in adults only on the TV is not offered here to a kid.
     */
    private void addActions() {
        mActions.add(0, getString(R.string.player_settings), () -> click(ID_QUALITY));
        mActions.add(ID_CAPTIONS, getString(R.string.player_captions), () -> click(ID_CAPTIONS));
        mActions.add(0, getString(R.string.player_speed), () -> longClick(ID_SPEED));
        mActions.add(0, getString(R.string.player_loop), () -> longClick(ID_REPEAT));
        mActions.add(ID_FIT, getString(R.string.player_fill), () -> {
            boolean fill = mPlayerView.getResizeMode() != com.google.android.exoplayer2.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM;
            mPlayerView.setResizeMode(fill ? com.google.android.exoplayer2.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    : com.google.android.exoplayer2.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
            mActions.setOn(ID_FIT, fill);
        });
        mActions.add(ID_CHAPTERS, getString(R.string.player_chapters), this::showChapters);
        mActions.setVisible(ID_CHAPTERS, false);
        boolean signed = com.liskovsoft.youtubeapi.service.YouTubeSignInService.instance().isSigned();
        boolean kid = com.liskovsoft.smartyoutubetv2.common.utils.ParentGate.isKidsProfile(this);
        // Subscribe is something the TV lets a kid do on their own (the card's menu has it here too)
        if (signed) {
            mActions.add(ID_SUBSCRIBE, getString(R.string.player_subscribe), () -> click(ID_SUBSCRIBE));
        }
        // The rest acts as the signed-in account: never on a kid's phone
        if (signed && !kid) {
            mActions.add(0, getString(R.string.player_bell), () -> longClick(ID_SUBSCRIBE));
            mActions.add(ID_LIKE, getString(R.string.player_like), () -> click(ID_LIKE));
            mActions.add(ID_DISLIKE, getString(R.string.player_dislike), () -> click(ID_DISLIKE));
            mActions.add(ID_SAVE, getString(R.string.player_save), () -> click(ID_SAVE));
            mActions.add(0, getString(R.string.player_share), () -> click(ID_SHARE));
            mActions.add(0, getString(R.string.player_queue), () -> click(ID_QUEUE));
        }

        // To a TV at the same spot; in kids mode behind the parent PIN, and HearthTube TVs only
        mActions.add(0, getString(R.string.player_cast), () -> com.thesiegs.hearthtube.mobile.cast.CastToTv.open(this,
                new com.thesiegs.hearthtube.mobile.cast.CastToTv.Source() {
                    @Override
                    public String videoId() {
                        Video video = mEngine != null ? mEngine.getVideo() : null;
                        return video != null ? video.videoId : null;
                    }

                    @Override
                    public long positionMs() {
                        return mEngine != null ? mEngine.getPositionMs() : 0;
                    }

                    @Override
                    public void pauseHere() {
                        setPlayWhenReady(false);
                    }
                }));

        if (!com.liskovsoft.smartyoutubetv2.common.utils.ParentGate.isKidsProfile(this)) { // an adult step: not for kids
            mActions.add(0, getString(R.string.player_report), () -> {
                Video video = mEngine != null ? mEngine.getVideo() : null;

                if (video != null) {
                    ReportPresenter.showReport(this, video);
                }
            });
        }
    }

    private void click(int id) {
        if (mPresenter != null) {
            mPresenter.onButtonClicked(id, getButtonState(id));
        }
    }

    private void longClick(int id) {
        if (mPresenter != null) {
            mPresenter.onButtonLongClicked(id, getButtonState(id));
        }
    }

    private void hideSeekText() {
        mSeekText.setVisibility(View.GONE);
    }

    private void toggleControls() {
        showControls(!mControlsShown);
    }

    /**
     * A tap shows or hides the controls (after waiting to see if a second one follows). Two taps seek, ten seconds
     * back on the left, ten forward on the right, and more taps in a row keep going; two in the middle pause or play.
     */
    private boolean onPlayerTouch(View view, MotionEvent event) {
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        // Raw: the page moves under the finger while it pulls down, so the view's own coordinates would drift
        float dx = event.getRawX() - mDownX;
        float dy = event.getRawY() - mDownY;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = event.getRawX();
                mDownY = event.getRawY();
                mDownAt = event.getEventTime();
                mPullingDown = false;
                mFrame.animate().cancel();
                if (mVelocity != null) {
                    mVelocity.recycle();
                }
                mVelocity = android.view.VelocityTracker.obtain();
                mVelocity.addMovement(event);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mVelocity != null) {
                    mVelocity.addMovement(event);
                }
                if (!mPullingDown && mMode == MODE_STACK && canPip() && isPullDown(dx, dy, slop)) {
                    mPullingDown = true; // as YouTube's player, the page comes down with the finger
                }
                if (mPullingDown) {
                    mFrame.setTranslationY(Math.max(0, dy - slop));
                }
                return true;
            case MotionEvent.ACTION_UP:
                boolean tap = Math.abs(dx) < slop && Math.abs(dy) < slop && event.getEventTime() - mDownAt < 300;

                if (mPullingDown) {
                    float speed = 0;
                    if (mVelocity != null) {
                        mVelocity.addMovement(event);
                        mVelocity.computeCurrentVelocity(1000);
                        speed = mVelocity.getYVelocity();
                    }
                    endPullDown(pullDownDone(dy, speed, slop, ViewConfiguration.get(this).getScaledMinimumFlingVelocity()));
                } else if (tap) {
                    onTap(event.getX(), view.getWidth(), event.getEventTime());
                }

                return true;
            case MotionEvent.ACTION_CANCEL:
                if (mPullingDown) {
                    endPullDown(false);
                }
                return true;
            default:
                return true;
        }
    }

    /** A drag down the video, well more down than sideways: the page follows it toward the small window */
    static boolean isPullDown(float dx, float dy, int slop) {
        return dy > slop && dy > 2 * Math.abs(dx);
    }

    /**
     * Let go: the small window when the page came down far enough (as before: six touch slops) or was flung down;
     * pushed back up or let go early, it goes back
     */
    static boolean pullDownDone(float dy, float velocityY, int slop, int minFling) {
        return velocityY >= 0 && (dy > 6 * slop || velocityY > 3 * minFling);
    }

    private void endPullDown(boolean toSmallWindow) {
        mPullingDown = false;

        if (toSmallWindow) {
            mFrame.setTranslationY(0); // the small window shows the video as it is
            enterPip();
        } else {
            mFrame.animate().translationY(0).setDuration(180).start();
        }
    }

    private void onTap(float x, int width, long now) {
        if (now < mSeekingUntil || now - mLastTapAt < DOUBLE_TAP_MS) {
            mHandler.removeCallbacks(mSingleTap);
            mLastTapAt = 0;
            doubleTap(x, width, now);
        } else {
            mLastTapAt = now;
            mHandler.postDelayed(mSingleTap, DOUBLE_TAP_MS);
        }
    }

    private void doubleTap(float x, int width, long now) {
        if (mEngine == null) {
            return;
        }

        if (x > width * 0.4f && x < width * 0.6f) {
            mEngine.setPlayWhenReady(!mEngine.getPlayWhenReady());
            return;
        }

        boolean forward = x >= width * 0.5f;
        long step = forward ? SEEK_STEP_MS : -SEEK_STEP_MS;

        if (now >= mSeekingUntil) {
            mSeekedMs = 0;
        }

        long duration = mEngine.getDurationMs();
        long target = Math.max(0, mEngine.getPositionMs() + step);

        if (duration > 0) {
            target = Math.min(target, duration);
        }

        mEngine.setPositionMs(target);
        mSeekedMs += step;
        mSeekingUntil = now + KEEP_SEEKING_MS;
        showSeekText(forward, mSeekedMs);
    }

    private void showSeekText(boolean forward, long seekedMs) {
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) mSeekText.getLayoutParams();
        int margin = (int) (getResources().getDisplayMetrics().widthPixels * 0.2f);
        params.gravity = Gravity.CENTER_VERTICAL | (forward ? Gravity.END : Gravity.START);
        params.setMarginStart(forward ? 0 : margin);
        params.setMarginEnd(forward ? margin : 0);
        mSeekText.setLayoutParams(params);
        mSeekText.setText((seekedMs > 0 ? "+" : "−") + Math.abs(seekedMs) / 1000 + " s");
        mSeekText.setVisibility(View.VISIBLE);
        mHandler.removeCallbacks(mHideSeekText);
        mHandler.postDelayed(mHideSeekText, KEEP_SEEKING_MS);
    }

    /** Ticks on the seek bar where the chapters (or SponsorBlock's segments) start */
    private void applySegments() {
        View bar = mPlayerView.findViewById(com.google.android.exoplayer2.ui.R.id.exo_progress);

        if (!(bar instanceof com.google.android.exoplayer2.ui.DefaultTimeBar) || mEngine == null) {
            return;
        }

        com.google.android.exoplayer2.ui.DefaultTimeBar timeBar = (com.google.android.exoplayer2.ui.DefaultTimeBar) bar;

        if (mSegments == null || mSegments.isEmpty()) {
            timeBar.setAdGroupTimesMs(null, null, 0);
            return;
        }

        long duration = mEngine.getDurationMs();

        if (duration <= 0) { // the length isn't known yet: try again shortly
            if (mSegmentTries++ < 10) {
                mHandler.postDelayed(this::applySegments, 1000);
            }

            return;
        }

        long[] times = new long[mSegments.size()];
        boolean[] played = new boolean[times.length];

        for (int i = 0; i < times.length; i++) {
            times[i] = (long) (mSegments.get(i).startProgress * duration);
        }

        timeBar.setAdGroupTimesMs(times, played, times.length);
    }

    private void showChapters() {
        if (mChapters == null || mChapters.isEmpty()) {
            return;
        }

        AppDialogPresenter dialog = AppDialogPresenter.instance(this);

        for (Video chapter : mChapters) {
            long seconds = chapter.startTimeMs / 1000;
            String time = seconds >= 3600
                    ? String.format(java.util.Locale.US, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                    : String.format(java.util.Locale.US, "%d:%02d", seconds / 60, seconds % 60);
            dialog.appendSingleButton(UiOptionItem.from(time + "  " + chapter.getTitle(), option -> {
                setPositionMs(chapter.startTimeMs);
                dialog.closeDialog();
            }));
        }

        dialog.showDialog(getString(R.string.player_chapters));
    }

    // Lifecycle: the engine lives while the screen is visible, as on the TV

    @Override
    protected void onStart() {
        super.onStart();
        initializePlayer();
    }

    @Override
    protected void onStop() {
        super.onStop();
        maybeReleasePlayer();
    }

    @Override
    protected void onResume() {
        super.onResume();
        initializePlayer();
        mPresenter.onViewResumed();
        blockEngine(false);
        hideSystemBarsInLandscape();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mPresenter.onViewPaused();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mHandler.removeCallbacksAndMessages(null); // taps, seek text and the segment retries must not outlive the screen
        releasePlayer();
        unregisterReceiver(mPipToggle);
        if (sPip != null && sPip.get() == this) {
            sPip = null;
        }

        ViewTeardown.destroyed(mPresenter, this);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyLayout();
        hideSystemBarsInLandscape();
    }

    /** The video alone (a phone sideways) takes the whole screen; with the watch page, the system bars stay */
    private void hideSystemBarsInLandscape() {
        boolean full = mMode == MODE_FULL;
        int flags = full
                ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                : View.SYSTEM_UI_FLAG_VISIBLE;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void initializePlayer() {
        if (mPlayer != null) {
            return;
        }

        DefaultTrackSelector trackSelector = new RestoreTrackSelector(new AdaptiveTrackSelection.Factory());
        mEngine.setTrackSelector(trackSelector);
        mPlayer = mInitializer.createPlayer(this, new CustomOverridesRenderersFactory(this), trackSelector);
        mEngine.setPlayer(mPlayer);
        mPlayerView.setPlayer(mPlayer);
        mPlayer.addListener(mPlayState);

        // Captions drawn by the TV's own manager, so they follow the caption style and size chosen in Settings
        if (mPlayerView.getSubtitleView() != null) {
            mPlayerView.getSubtitleView().setVisibility(View.GONE);
        }

        mSubtitleManager = new SubtitleManager(mSubtitleView);

        if (mPlayer.getTextComponent() != null) {
            mPlayer.getTextComponent().addTextOutput(mSubtitleManager);
        }
        mEngine.setPlayerView(new com.liskovsoft.smartyoutubetv2.common.exoplayer.controller.PlayerView() {
            @Override
            public void setQualityInfo(String info) {
            }

            @Override
            public void setVideo(Video video) {
            }
        });

        mPresenter.setView(this);
        mPresenter.onEngineInitialized();

        // This ExoPlayer is too old to have setHandleAudioBecomingNoisy
        if (!mNoisyRegistered) {
            registerReceiver(mBecomingNoisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            mNoisyRegistered = true;
        }
    }

    private void maybeReleasePlayer() {
        if (!mEngineBlocked) {
            releasePlayer();
        }
    }

    private void releasePlayer() {
        if (mPlayer == null) {
            return;
        }

        if (mNoisyRegistered) {
            unregisterReceiver(mBecomingNoisy);
            mNoisyRegistered = false;
        }

        // A video opened from the small window: this player closes after the new one has started, and the presenter
        // is the new one's now; its engine stays
        if (mPresenter.getPlayer() == this) {
            mPresenter.onEngineReleased();
        }

        if (mSubtitleManager != null && mPlayer.getTextComponent() != null) {
            mPlayer.getTextComponent().removeTextOutput(mSubtitleManager);
        }

        mSubtitleManager = null;
        mPlayer.removeListener(mPlayState);
        mPlayerView.setPlayer(null);
        mInitializer.release();
        mEngine.release();
        mPlayer = null;
    }

    // PlayerManager

    @Override
    public void setVideo(Video video) {
        mEngine.setVideo(video);

        mChapters = null;
        mSegments = null;
        mSegmentTries = 0;
        mActions.setVisible(ID_CHAPTERS, false);

        if (video != null) {
            mTitle.setText(video.getTitleFull() != null ? video.getTitleFull() : "");
            mPanel.setVideo(video);
        }
    }

    @Override
    public Video getVideo() {
        return mEngine.getVideo();
    }

    @Override
    public void finish() {
        super.finish();
    }

    @Override
    public void finishReally() {
        if (!mFinishing) {
            mFinishing = true;
            super.finish();
        }
    }

    @Override
    public void showBackground(String url) {
    }

    @Override
    public void showBackgroundColor(int colorResId) {
    }

    @Override
    public void resetPlayerState() {
        mEngine.resetPlayerState();
    }

    @Override
    public boolean isEmbed() {
        return false;
    }

    @Override
    public boolean isEmbedMuted() { // the phone player is never a muted preview
        return false;
    }

    // PlayerEngine

    @Override
    public Throwable getUnthrownError() {
        return mEngine != null ? mEngine.getUnthrownError() : null;
    }

    @Override
    public void openSabr(MediaItemFormatInfo formatInfo) {
        mEngine.openSabr(formatInfo);
    }

    @Override
    public void openDash(MediaItemFormatInfo formatInfo) {
        mEngine.openDash(formatInfo);
    }

    @Override
    public void openDash(InputStream dashManifest) {
        mEngine.openDash(dashManifest);
    }

    @Override
    public void openDashUrl(String dashManifestUrl) {
        mEngine.openDashUrl(dashManifestUrl);
    }

    @Override
    public void openHlsUrl(String hlsPlaylistUrl) {
        mEngine.openHlsUrl(hlsPlaylistUrl);
    }

    @Override
    public void openUrlList(List<String> urlList) {
        mEngine.openUrlList(urlList);
    }

    @Override
    public void openMerged(MediaItemFormatInfo formatInfo, String hlsPlaylistUrl) {
        mEngine.openMerged(formatInfo, hlsPlaylistUrl);
    }

    @Override
    public void openMerged(InputStream dashManifest, String hlsPlaylistUrl) {
        mEngine.openMerged(dashManifest, hlsPlaylistUrl);
    }

    @Override
    public long getPositionMs() {
        return mEngine.getPositionMs();
    }

    @Override
    public void setPositionMs(long positionMs) {
        mEngine.setPositionMs(positionMs);
    }

    @Override
    public long getDurationMs() {
        return mEngine.getDurationMs();
    }

    @Override
    public void setPlayWhenReady(boolean play) {
        mEngine.setPlayWhenReady(play);
    }

    @Override
    public boolean getPlayWhenReady() {
        return mEngine.getPlayWhenReady();
    }

    @Override
    public boolean isPlaying() {
        return mEngine.isPlaying();
    }

    @Override
    public boolean isLoading() {
        return mEngine.isLoading();
    }

    @Override
    public List<FormatItem> getVideoFormats() {
        return mEngine.getVideoFormats();
    }

    @Override
    public List<FormatItem> getAudioFormats() {
        return mEngine.getAudioFormats();
    }

    @Override
    public List<FormatItem> getSubtitleFormats() {
        return mEngine.getSubtitleFormats();
    }

    @Override
    public void setFormat(FormatItem option) {
        mEngine.selectFormat(option);
    }

    @Override
    public FormatItem getVideoFormat() {
        return mEngine.getVideoFormat();
    }

    @Override
    public FormatItem getAudioFormat() {
        return mEngine.getAudioFormat();
    }

    @Override
    public FormatItem getSubtitleFormat() {
        return mEngine.getSubtitleFormat();
    }

    @Override
    public boolean isEngineInitialized() {
        return mPlayer != null;
    }

    @Override
    public void restartEngine() {
        releasePlayer();
        initializePlayer();
    }

    @Override
    public void reloadPlayback() {
        if (mPlayer != null) {
            mPresenter.onEngineReleased();
            mPresenter.onEngineInitialized();
        }
    }

    @Override
    public void blockEngine(boolean block) {
        mEngineBlocked = block;
    }

    @Override
    public boolean isEngineBlocked() {
        return mEngineBlocked;
    }

    /** Adults only ({@link #canPip}): a kid's phone doesn't play in a corner of the screen over other apps */
    @Override
    public boolean isInPIPMode() {
        return isInPictureInPictureMode();
    }

    @Override
    public boolean containsMedia() {
        return mEngine.containsMedia();
    }

    @Override
    public void setSpeed(float speed) {
        mEngine.setSpeed(speed);
    }

    @Override
    public float getSpeed() {
        return mEngine.getSpeed();
    }

    @Override
    public void setPitch(float pitch) {
        mEngine.setPitch(pitch);
    }

    @Override
    public float getPitch() {
        return mEngine.getPitch();
    }

    @Override
    public void setVolume(float volume) {
        mEngine.setVolume(volume);
    }

    @Override
    public float getVolume() {
        return mEngine.getVolume();
    }

    @Override
    public void setResizeMode(int mode) {
        mPlayerView.setResizeMode(mode);
    }

    @Override
    public int getResizeMode() {
        return mPlayerView.getResizeMode();
    }

    @Override
    public void setZoomPercents(int percents) {
    }

    @Override
    public void setAspectRatio(float ratio) {
    }

    @Override
    public void setRotationAngle(int angle) {
    }

    @Override
    public void setVideoFlipEnabled(boolean enabled) {
    }

    @Override
    public void setVideoGravity(int gravity) {
    }

    // PlayerUI: the TV's suggestion rows are Up next on the watch page; chat and storyboards have no phone version yet

    @Override
    public void updateSuggestions(VideoGroup group) {
        if (group == null) {
            return;
        }

        if (group.isChapters()) { // the chapters ride in as a row; here they are a button's list
            mChapters = new ArrayList<>(group.getVideos());
            mActions.setVisible(ID_CHAPTERS, true);
            return;
        }

        boolean first = mPanel.isSuggestionsEmpty();
        mPanel.updateSuggestions(group);
        if (first) {
            mPanel.scrollUpNextToTop();
        }
    }

    @Override
    public void removeSuggestions(VideoGroup group) {
        if (group != null) {
            group.setAction(VideoGroup.ACTION_REMOVE);
            mPanel.updateSuggestions(group);
        }
    }

    @Override
    public int getSuggestionsIndex(VideoGroup group) {
        return -1;
    }

    @Override
    public VideoGroup getSuggestionsByIndex(int index) {
        return null;
    }

    @Override
    public void focusSuggestedItem(int index) {
    }

    @Override
    public void focusSuggestedItem(Video video) {
    }

    @Override
    public void resetSuggestedPosition() {
    }

    @Override
    public boolean isSuggestionsEmpty() {
        return mPanel.isSuggestionsEmpty();
    }

    @Override
    public void clearSuggestions() {
        mPanel.clearSuggestions();
    }

    @Override
    public void showOverlay(boolean show) {
        showControls(show);
    }

    @Override
    public boolean isOverlayShown() {
        return mControlsShown;
    }

    @Override
    public void showSuggestions(boolean show) {
    }

    @Override
    public boolean isSuggestionsShown() {
        return false;
    }

    @Override
    public void showControls(boolean show) {
        if (show) {
            mPlayerView.showController();
        } else {
            mPlayerView.hideController();
        }
    }

    @Override
    public boolean isControlsShown() {
        return mControlsShown;
    }

    @Override
    public int getButtonState(int buttonId) {
        Integer state = mButtonStates.get(buttonId);
        return state != null ? state : BUTTON_OFF;
    }

    @Override
    public void setButtonState(int buttonId, int buttonState) {
        mButtonStates.put(buttonId, buttonState);
        mActions.setOn(buttonId, buttonState == BUTTON_ON);
    }

    @Override
    public void setChannelIcon(String iconUrl) {
        mPanel.setChannelIcon(iconUrl);
    }

    @Override
    public void setSeekPreviewTitle(String title) {
    }

    @Override
    public void setNextTitle(Video nextVideo) {
    }

    @Override
    public void showDebugInfo(boolean show) {
    }

    @Override
    public void showSubtitles(boolean show) {
        if (mSubtitleManager != null) {
            mSubtitleManager.show(show);
        }
    }

    @Override
    public void loadStoryboard() {
    }

    @Override
    public void setTitle(String title) {
        mTitle.setText(title);
        mPanel.setTitle(title);
    }

    @Override
    public void showProgressBar(boolean show) {
        mProgress.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    @Override
    public void setSeekBarSegments(List<SeekBarSegment> segments) {
        mSegments = segments;
        mSegmentTries = 0;
        applySegments();
    }

    @Override
    public void updateEndingTime() {
    }

    @Override
    public void setChatReceiver(ChatReceiver chatReceiver) {
    }

    /** The video's box: 16:9 of its width beside or above the watch page, the whole space otherwise */
    private static final class AspectFrame extends FrameLayout {
        private boolean mAspect;

        AspectFrame(Context context) {
            super(context);
        }

        void setAspect(boolean aspect) {
            if (mAspect != aspect) {
                mAspect = aspect;
                requestLayout();
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (mAspect) {
                int width = MeasureSpec.getSize(widthMeasureSpec);
                int height = width * 9 / 16;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    height = Math.min(height, MeasureSpec.getSize(heightMeasureSpec));
                }
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }
}
