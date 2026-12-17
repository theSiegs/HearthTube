package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.BootDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView;
import com.liskovsoft.smartyoutubetv2.common.utils.LaunchGate;
import com.liskovsoft.smartyoutubetv2.common.utils.ParentGate;
import com.liskovsoft.smartyoutubetv2.common.app.views.SplashView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.common.misc.LocalDriveBackupWorker;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.StreamReminderService;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.RemovedSettingsReset;
import com.liskovsoft.smartyoutubetv2.common.proxy.ProxyManager;
import com.liskovsoft.smartyoutubetv2.common.utils.IntentExtractor;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.HomeChannelsCleanup;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.List;

public class SplashPresenter extends BasePresenter<SplashView> {
    private static final String TAG = SplashPresenter.class.getSimpleName();
    private static final long APP_INIT_DELAY_MS = 10_000;
    private static final long UPDATES_CHECK_DELAY_MS = 20_000;
    @SuppressLint("StaticFieldLeak")
    private static SplashPresenter sInstance;
    private static boolean sRunOnce;
    private boolean mRunPerInstance;
    private final List<IntentProcessor> mIntentChain = new ArrayList<>();
    private String mBridgePackageName;
    private final Runnable mRunAppInitTasks = this::runAppInitTasks;
    private final Runnable mCheckForUpdatesTask = this::checkForUpdates;
    private final Runnable mWarmUpCacheTask = () -> YouTubeServiceManager.instance().warmUpCacheIfNeeded();

    private interface IntentProcessor {
        boolean process(Intent intent);
    }

    private SplashPresenter(Context context) {
        super(context);
    }

    public static SplashPresenter instance(Context context) {
        if (sInstance == null) {
            sInstance = new SplashPresenter(context);
        }

        sInstance.setContext(context);

        return sInstance;
    }

    public static void unhold() {
        if (sInstance != null) {
            Utils.removeCallbacks(sInstance.mRunAppInitTasks, sInstance.mCheckForUpdatesTask, sInstance.mWarmUpCacheTask);
        }
        sInstance = null;
    }

    @Override
    public void onViewInitialized() {
        if (getView() == null) {
            return;
        }

        // Before the master password check below: a password with no switch left to clear it must not lock anyone out
        RemovedSettingsReset.runOnce(getContext());

        Utils.cancelFinishTheApp(getContext());

        runOnceTasks();
        runPerInstanceTasks();
        runPerViewTasks();
    }

    private void runOnceTasks() {
        if (!sRunOnce) {
            sRunOnce = true;
            RxHelper.setupGlobalErrorHandler();
            initGlobalPrefs();
            initProxy();
            initVideoStateService();
            initStreamReminderService();
            // HearthTube: settle where "Include pre-releases" starts, once, so a later update can't change it
            com.liskovsoft.smartyoutubetv2.common.utils.UpdateChannels.init(getContext());
        }
    }

    private void runPerInstanceTasks() {
        if (!mRunPerInstance) {
            mRunPerInstance = true;
            initIntentChain();
            Utils.post(mWarmUpCacheTask);
            Utils.postDelayed(mRunAppInitTasks, APP_INIT_DELAY_MS);
        }
    }

    private void runPerViewTasks() {
        Utils.postDelayed(mCheckForUpdatesTask, UPDATES_CHECK_DELAY_MS);
        Utils.updateRemoteControlService(getContext());

        // Read before checkMasterPassword(): it may finish the view, leaving getView() null
        Intent newIntent = getView().getNewIntent();

        // HearthTube: another adult's profile since the last launch? Not into the last one's video then
        com.liskovsoft.smartyoutubetv2.common.utils.HearthViewer.onLaunch(getContext());
        com.liskovsoft.smartyoutubetv2.common.utils.ParentChannel.onLaunch(getContext()); // a kids profile: the parent's lists in, the log out

        checkMasterPassword(() -> applyNewIntent(getView().getNewIntent()));

        // HearthTube: no Shorts in kids profiles; an adult's own Shorts settings come back in their profile
        com.liskovsoft.smartyoutubetv2.common.utils.KidsShorts.apply(getContext());
        // and no videos from AI channels there (AiSList); adults get a label
        com.liskovsoft.smartyoutubetv2.common.utils.AiSlopList.init(getContext());

        // Works with Hearth: its clock format and language may have changed while we were away
        com.liskovsoft.smartyoutubetv2.common.utils.HearthLook.refresh(getContext());

        // should be placed after Intent chain
        int follow = ProfilePickerPresenter.instance(getContext()).followGoogleTvProfile(newIntent);

        boolean pickerShown = follow == ProfilePickerPresenter.FOLLOW_PICKER;

        if (follow == ProfilePickerPresenter.FOLLOW_NONE) {
            showAccountSelectionIfNeeded(newIntent);
            pickerShown = ProfilePickerPresenter.shouldShow(getContext(), newIntent);
        }

        if (!pickerShown) {
            requireAccount(newIntent);
        }

        // The Google TV profile already says who's watching
        if (follow != ProfilePickerPresenter.FOLLOW_SWITCHED) {
            checkAccountPassword();
        }
    }

    private void runAppInitTasks() {
        enableHistoryIfNeeded();
        new Thread(() -> HomeChannelsCleanup.runOnce(getContext()), "HomeChannelsCleanup").start();
        LocalDriveBackupWorker.schedule(getContext());
    }

    /**
     * HearthTube: nobody watches signed out (there's no guest): pick an account, or, in a copy
     * nobody has signed in to yet, the welcome with "Sign in". A deep link (cast, shared link) plays first.
     */
    private void requireAccount(Intent intent) {
        if (com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount() != null) {
            return;
        }

        // A kids profile asks whatever opened the app (LaunchGate); an adult's link plays first
        boolean ask = LaunchGate.decide(ParentGate.isKidsProfile(getContext()), false, ProfilePickerPresenter.isDeepLinkIntent(intent))
                == LaunchGate.Decision.ASK;

        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().loadAccounts(accounts -> {
            if (!ask) {
                return;
            }

            if (accounts == null || accounts.isEmpty()) {
                ProfilePickerPresenter.instance(getContext()).showWelcomeIfNeeded();
            } else if (ParentGate.isKidsProfile(getContext())) {
                ProfilePickerPresenter.instance(getContext()).askToSignIn(); // a parent chooses, never a chooser for a kid
            } else {
                ProfilePickerPresenter.instance(getContext()).openPicker(accounts);
            }
        });
    }

    private void showAccountSelectionIfNeeded(Intent newIntent) {
        if (!ProfilePickerPresenter.isEnabled(getContext())) {
            AccountSelectionPresenter.instance(getContext()).show();
        } else if (ProfilePickerPresenter.shouldShow(getContext(), newIntent)) {
            // The picker fully replaces the native dialog, warm launches included.
            // The activity itself attaches as the ProfilePickerPresenter's view and triggers
            // show() once it's created - same relationship as SplashActivity/SplashPresenter.
            ProfilePickerPresenter.instance(getContext()).openPicker(getSignInService().getAccounts());
        }
    }

    private void checkAccountPassword() {
        AccountsData data = AccountsData.instance(getContext());
        // Block even if the password was accepted before
        if (data.getAccountPassword() != null) {
            data.setPasswordAccepted(false);
            PlaybackPresenter.instance(getContext()).forceFinish();
            BrowsePresenter.instance(getContext()).updateSections();
        }
    }

    private void checkForUpdates() {
        BootDialogPresenter updatePresenter = BootDialogPresenter.instance(getContext());
        updatePresenter.start();
    }

    private void initVideoStateService() {
        if (getContext() != null) {
            VideoStateService.instance(getContext());
        }
    }

    private void initStreamReminderService() {
        if (getContext() != null) {
            StreamReminderService.instance(getContext()).startStop();
        }
    }

    /**
     * Need to be the first line and executed on earliest stage once.<br/>
     * Do init media service language and context.<br/>
     * NOTE: this command should run before using any of the media service api.
     */
    private void initGlobalPrefs() {
        Log.d(TAG, "initGlobalData called...");

        if (getContext() != null) {
            // 1) Auth token storage init
            // 2) Media service language setup (I assume that context has proper language)
            GlobalPreferences.instance(getContext());
        }
    }

    private void initProxy() {
        if (getContext() != null) {
            // Apply proxy config after global prefs but before starting networking.
            if (GeneralData.instance(getContext()).isProxyEnabled()) {
                new ProxyManager(getContext()).configureSystemProxy();
            }
        }
    }

    private void enableHistoryIfNeeded() {
        // Account history might be turned off (common issue).
        GeneralData generalData = GeneralData.instance(getContext());
        int historyState = generalData.getHistoryState();
        if (historyState != GeneralData.HISTORY_AUTO) {
            MediaServiceManager.instance().enableHistory(historyState != GeneralData.HISTORY_DISABLED);
        }
    }

    public String getBridgePackageName() {
        return mBridgePackageName;
    }

    private void initIntentChain() {
        mIntentChain.add(intent -> {
            String accountName = IntentExtractor.extractAccountName(intent);

            if (accountName != null) {
                List<Account> accounts = getSignInService().getAccounts();
                for (Account account : accounts) {
                    if (Helpers.equals(account.getName(), accountName)) {
                        AccountSelectionPresenter.instance(getContext()).selectAccount(account);
                        break;
                    }
                }
            }

            return false;
        });

        // HearthTube: settings, opened by Hearth's page for a kid
        mIntentChain.add(intent -> {
            if (com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.SettingsDeepLink.isOpenSettings(intent)) {
                com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.SettingsDeepLink.open(getContext(), intent);
                return true;
            }

            return false;
        });

        // HearthTube: a kids profile with nobody signed in opens nothing (a link, a cast, a search, Watch Next): the
        // welcome asks for a parent to sign in
        mIntentChain.add(intent -> {
            if (LaunchGate.isClosed(getContext())) {
                getViewManager().startDefaultView();
                return true;
            }

            return false;
        });

        mIntentChain.add(intent -> {
            String searchText = IntentExtractor.extractSearchText(intent);

            if (searchText != null || IntentExtractor.isStartVoiceCommand(intent)) {
                SearchPresenter searchPresenter = SearchPresenter.instance(getContext());
                if (IntentExtractor.isInstantPlayCommand(intent)) {
                    searchPresenter.startPlay(searchText);
                } else {
                    searchPresenter.startSearch(searchText);
                }
                return true;
            }

            return false;
        });

        mIntentChain.add(intent -> {
            String channelId = null;

            try {
                channelId = IntentExtractor.extractChannelId(intent);
            } catch (IllegalArgumentException e) {
                MessageHelpers.showLongMessage(getContext(), e.getMessage());
            }

            if (channelId != null) {
                ChannelPresenter channelPresenter = ChannelPresenter.instance(getContext());
                channelPresenter.openChannel(channelId);
                return true;
            }

            return false;
        });

        mIntentChain.add(intent -> {
            String playlistId = IntentExtractor.extractPlaylistId(intent);

            if (playlistId != null) {
                Video video = new Video();
                video.playlistId = playlistId;
                ChannelUploadsPresenter.instance(getContext()).openChannel(video);
                return true;
            }

            return false;
        });

        // Should come after playlist
        mIntentChain.add(intent -> {
            String videoId = IntentExtractor.extractVideoId(intent);

            if (videoId != null) {
                long timeMs = IntentExtractor.extractVideoTimeMs(intent);
                PlaybackPresenter playbackPresenter = PlaybackPresenter.instance(getContext());

                // Something is playing (or paused) in the player: queue it instead of replacing it
                if (IntentExtractor.isAddToQueueIntent(intent) && playbackPresenter.getView() != null && playbackPresenter.getVideo() != null) {
                    addToPlaybackQueue(videoId, timeMs);
                    return true;
                }

                boolean finishOnEnded = IntentExtractor.hasFinishOnEndedFlag(intent);
                boolean incognito = IntentExtractor.isIncognitoIntent(intent);
                playbackPresenter.openVideo(videoId, finishOnEnded, timeMs, incognito);

                enablePlayerOnlyModeIfNeeded(intent);

                return true;
            }

            return false;
        });

        // NOTE: doesn't work very well. E.g. there's problems with focus or conflicts with 'boot to' section option.
        mIntentChain.add(intent -> {
            if (!GeneralData.instance(getContext()).isSelectChannelSectionEnabled()) {
                return false;
            }

            int sectionId = -1;

            // ATV channel icon clicked
            if (IntentExtractor.isSubscriptionsUrl(intent)) {
                sectionId = MediaGroup.TYPE_SUBSCRIPTIONS;
            } else if (IntentExtractor.isHistoryUrl(intent)) {
                sectionId = MediaGroup.TYPE_HISTORY;
            } else if (IntentExtractor.isRecommendedUrl(intent)) {
                sectionId = MediaGroup.TYPE_HOME;
            }

            if (sectionId != -1) {
                getViewManager().startDefaultView(); // Nvidia Shield fix
                BrowsePresenter.instance(getContext()).selectSection(sectionId);

                return true;
            }

            return false;
        });

        // Should come last
        mIntentChain.add(intent -> {
            ViewManager viewManager = getViewManager();
            viewManager.startDefaultView();

            // For debug purpose when using ATV bridge.
            if (IntentExtractor.hasData(intent) && !IntentExtractor.isATVChannelUrl(intent) && !IntentExtractor.isRootUrl(intent)) {
                MessageHelpers.showLongMessage(getContext(), String.format("Can't process intent: %s", Helpers.toString(intent)));
            }

            return true;
        });
    }

    public void applyNewIntent(Intent intent) {
        if (intent != null) {
            String oldBridgeName = mBridgePackageName;
            mBridgePackageName = intent.getStringExtra("bridge_package_name");
            if (!Helpers.equals(oldBridgeName, mBridgePackageName)) {
                updateBadgeIcon();
            }
        }

        for (IntentProcessor processor : mIntentChain) {
            if (processor.process(intent)) {
                break;
            }
        }
    }

    private void checkMasterPassword(Runnable onSuccess) {
        String password = GeneralData.instance(getContext()).getMasterPassword();

        // No passwd or the app already started
        if (password == null || getViewManager().getTopView() != null) {
            onSuccess.run();
            getView().finishView(); // critical part, fix black screen on app exit
        } else {
            SimpleEditDialog.showPassword(
                    getContext(),
                    getContext().getString(R.string.enter_master_password),
                    null,
                    newValue -> {
                        if (Utils.passwordMatch(password, newValue)) {
                            onSuccess.run();
                            return true;
                        }

                        return false;
                    },
                    () -> getView().finishView() // critical part, fix black screen on app exit
            );
        }
    }

    /**
     * Appends the video to the playback queue. Title and author are fetched in the background so the queue dialog can show them.
     */
    private void addToPlaybackQueue(String videoId, long timeMs) {
        Video video = Video.from(videoId);
        video.fromQueue = true;
        video.pendingPosMs = timeMs;
        Playlist.instance().add(video);

        Context context = getContext();
        String added = context.getString(R.string.added_to_playback_queue);

        RxHelper.execute(
                YouTubeServiceManager.instance().getMediaItemService().getMetadataObserve(videoId),
                metadata -> {
                    video.title = metadata.getTitle();
                    video.author = metadata.getAuthor();
                    MessageHelpers.showMessage(context, String.format("%s: %s", video.getTitle(), added));
                },
                error -> MessageHelpers.showMessage(context, added)
        );
    }

    private void enablePlayerOnlyModeIfNeeded(Intent intent) {
        ViewManager viewManager = getViewManager();

        boolean isRestartIntent = IntentExtractor.isRestartIntent(intent);
        boolean isExternalIntent = !isRestartIntent && !viewManager.isTopViewVisible();

        viewManager.enablePlayerOnlyMode(isExternalIntent);
    }

    private void updateBadgeIcon() {
        BrowseView browseView = BrowsePresenter.instance(getContext()).getView();

        if (browseView != null) {
            browseView.updateBadge();
        }
    }
}
