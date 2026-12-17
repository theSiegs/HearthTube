package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.content.Context;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSListSubmitter;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSListSubmitter.Channel;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSListSubmitter.Result;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import com.liskovsoft.smartyoutubetv2.common.utils.ParentGate;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

/**
 * HearthTube: "Report AI channel…" sends a video's channel (or a channel card's) to AiSList, the list HearthTube's
 * "Likely AI" labels and kids' filter come from: after a confirm, straight to AiSList's submission API
 * ({@link AiSListSubmitter}), with the video as the evidence. Channels already on the lists, or sent from here before,
 * aren't sent.
 * <p>
 * Not in kids' profiles: a report is public, an adult step. Nothing is kept on the device but the last handles sent
 * (so they aren't sent again) and a back-off time.
 */
public final class ReportPresenter {
    private static final long PANEL_CLOSE_MS = 300;

    private ReportPresenter() {
    }

    /** Whether "Report AI channel…" is offered for this video or channel card here */
    public static boolean canReport(Context context, Video video) {
        return context != null && video != null && !video.isChapter && (video.hasVideo() || hasChannel(video))
                && !ParentGate.isKidsProfile(context);
    }

    /** The long-press menu */
    public static void appendMenuButton(Context context, AppDialogPresenter dialog, Video video) {
        if (!canReport(context, video)) {
            return;
        }

        dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.report_menu), option -> {
            dialog.closeDialog();
            showReport(context, video);
        }));
    }

    /** Looks up the channel's handle, asks, sends (the phone player's Report button starts here too) */
    public static void showReport(Context context, Video video) {
        if (!canReport(context, video)) {
            return;
        }

        MessageHelpers.showMessage(context, R.string.report_looking_up);
        // The pause lets the menu finish closing before the confirm opens in the same dialog
        AiSListSubmitter.resolve(video, channel -> Utils.postDelayed(() -> send(context, channel), PANEL_CLOSE_MS));
    }

    /** Checks, asks, sends; when it can't be sent, says why */
    private static void send(Context context, Channel channel) {
        Result early = AiSListSubmitter.check(context, channel);

        if (early != null) {
            done(context, early, null);
            return;
        }

        AppDialogUtil.showConfirmationDialog(context, context.getString(R.string.report_confirm, channel.handle),
                () -> AiSListSubmitter.submit(context, channel, (result, sent, message) -> done(context, result, message)));
    }

    private static void done(Context context, Result result, String serverMessage) {
        int message;

        switch (result) {
            case SENT:
                message = R.string.report_sent;
                break;
            case LISTED:
                message = R.string.report_listed;
                break;
            case ALREADY_SENT:
                message = R.string.report_already_sent;
                break;
            case BUSY:
                message = R.string.report_busy;
                break;
            case WAITING:
                message = R.string.report_waiting;
                break;
            case TOO_MANY:
                message = R.string.report_too_many;
                break;
            case REFUSED:
                message = R.string.report_refused;
                break;
            case OFFLINE:
                message = R.string.report_offline;
                break;
            default: // NO_HANDLE, FAILED
                message = R.string.report_failed;
                break;
        }

        String text = context.getString(message);
        if (serverMessage != null && !serverMessage.isEmpty() && result != Result.SENT) {
            text = text + " (" + serverMessage + ")";
        }
        MessageHelpers.showLongMessage(context, text);
    }

    private static boolean hasChannel(Video video) {
        return video.channelId != null && !video.channelId.isEmpty();
    }
}
