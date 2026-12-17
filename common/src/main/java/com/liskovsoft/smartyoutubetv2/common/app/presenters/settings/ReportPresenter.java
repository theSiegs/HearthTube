package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.content.Context;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSListQrDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSListReport;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSListSubmitter;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSListSubmitter.Channel;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSListSubmitter.Result;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import com.liskovsoft.smartyoutubetv2.common.utils.ParentGate;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.List;

/**
 * HearthTube: "Report AI channel…" sends a video's channel (or a channel card's) to AiSList, the list HearthTube's
 * "Likely AI" labels and kids' filter come from. Two ways:
 * <ol>
 * <li>"Send the channel to AiSList": after a confirm, straight to AiSList's submission API ({@link AiSListSubmitter});
 * the video is the evidence. Channels already on the lists, or sent from here before, aren't sent.</li>
 * <li>"Show a QR code for AiSList's GitHub form": pick what is AI made and how sure, then a QR code opens AiSList's
 * "Report AI Channel" issue form on a phone, filled in. Also offered whenever sending doesn't work (offline, a 429 or
 * 403, no handle).</li>
 * </ol>
 * Not in kids' profiles: both ways leave the app (a report in public, a GitHub sign-in), an adult step. Nothing is
 * kept on the device but the last handles sent (so they aren't sent again) and a back-off time.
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

        dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.report_menu), option -> showReport(context, video)));
    }

    /** The report panel for this video (the phone player's Report button opens it too) */
    public static void showReport(Context context, Video video) {
        if (!canReport(context, video)) {
            return;
        }

        AppDialogPresenter dialog = AppDialogPresenter.instance(context);
        dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.report_send), option -> {
            dialog.closeDialog();
            resolve(context, video, channel -> send(context, channel));
        }));
        dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.report_form), option -> {
            dialog.closeDialog();
            resolve(context, video, channel -> Utils.postDelayed(() -> showForm(context, channel), PANEL_CLOSE_MS));
        }));
        String name = video.getAuthor();
        dialog.showDialog(name != null && !name.isEmpty() ? context.getString(R.string.report_title) + ": " + name
                : context.getString(R.string.report_title));
    }

    private static void resolve(Context context, Video video, AiSListSubmitter.ChannelCallback callback) {
        MessageHelpers.showMessage(context, R.string.report_looking_up);
        AiSListSubmitter.resolve(video, callback);
    }

    /** Checks, asks, sends; when it can't be sent, says why and opens the form */
    private static void send(Context context, Channel channel) {
        Result early = AiSListSubmitter.check(context, channel);

        if (early != null) {
            done(context, early, channel, null);
            return;
        }

        AppDialogUtil.showConfirmationDialog(context, context.getString(R.string.report_confirm, channel.handle),
                () -> AiSListSubmitter.submit(context, channel, (result, sent, message) -> done(context, result, sent, message)));
    }

    private static void done(Context context, Result result, Channel channel, String serverMessage) {
        int message;
        boolean offerForm = true;

        switch (result) {
            case SENT:
                message = R.string.report_sent;
                offerForm = false;
                break;
            case LISTED:
                message = R.string.report_listed;
                offerForm = false;
                break;
            case ALREADY_SENT:
                message = R.string.report_already_sent;
                offerForm = false;
                break;
            case BUSY:
                message = R.string.report_busy;
                offerForm = false;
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
            case NO_HANDLE:
                message = R.string.report_no_handle;
                break;
            default:
                message = R.string.report_failed;
                break;
        }

        String text = context.getString(message);
        if (serverMessage != null && !serverMessage.isEmpty() && result != Result.SENT) {
            text = text + " (" + serverMessage + ")";
        }
        MessageHelpers.showLongMessage(context, text);

        if (offerForm) {
            Utils.postDelayed(() -> showForm(context, channel), PANEL_CLOSE_MS);
        }
    }

    /** What is AI made and how sure, then the QR code for the filled-in form */
    private static void showForm(Context context, Channel channel) {
        if (channel.channelId == null && channel.handle == null) {
            MessageHelpers.showMessage(context, R.string.report_failed);
            return;
        }

        AppDialogPresenter dialog = AppDialogPresenter.instance(context);
        String[] reason = {AiSListReport.REASONS[0]};
        AiSListReport.Confidence[] confidence = {AiSListReport.Confidence.HIGH};

        List<OptionItem> reasons = new ArrayList<>();
        for (String tag : AiSListReport.REASONS) {
            reasons.add(UiOptionItem.from(tagLabel(context, tag), option -> reason[0] = tag, tag.equals(reason[0])));
        }
        dialog.appendRadioCategory(context.getString(R.string.report_reason), reasons);

        List<OptionItem> sure = new ArrayList<>();
        sure.add(UiOptionItem.from(context.getString(R.string.report_confidence_high),
                option -> confidence[0] = AiSListReport.Confidence.HIGH, true));
        sure.add(UiOptionItem.from(context.getString(R.string.report_confidence_medium),
                option -> confidence[0] = AiSListReport.Confidence.MEDIUM, false));
        dialog.appendRadioCategory(context.getString(R.string.report_confidence), sure);

        dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.report_show_qr), option -> {
            dialog.closeDialog();
            String url = AiSListReport.issueUrl(channel.handle, channel.channelId, channel.name, channel.videoId,
                    reason[0], confidence[0]);
            Utils.postDelayed(() -> AiSListQrDialog.show(context, context.getString(R.string.report_title), url), PANEL_CLOSE_MS);
        }));
        dialog.showDialog(context.getString(R.string.report_form));
    }

    private static boolean hasChannel(Video video) {
        return video.channelId != null && !video.channelId.isEmpty();
    }

    private static String tagLabel(Context context, String tag) {
        switch (tag) {
            case "music":
                return context.getString(R.string.report_tag_music);
            case "voiceover":
                return context.getString(R.string.report_tag_voiceover);
            case "images":
                return context.getString(R.string.report_tag_images);
            case "script":
                return context.getString(R.string.report_tag_script);
            default:
                return context.getString(R.string.report_tag_video);
        }
    }
}
