package com.liskovsoft.smartyoutubetv2.common.utils.phoneupdate;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.KidsMode;
import com.liskovsoft.smartyoutubetv2.common.utils.ParentGate;
import com.liskovsoft.smartyoutubetv2.common.utils.UpdateChannels;

/** HearthTube on phones: About's update lines ({@link PhoneUpdater}) */
public final class PhoneUpdateSettings {
    private PhoneUpdateSettings() {
    }

    public static void append(Context context, AppDialogPresenter dialog) {
        if (!KidsMode.isMobileBuild(context) || Build.VERSION.SDK_INT < 31) {
            return;
        }

        String version = PhoneUpdater.readyVersion(context);

        switch (PhoneUpdater.state(context)) {
            case BLOCKED:
                dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.phone_update_blocked), option -> {}));
                return; // nothing else could help
            case NOT_ALLOWED:
                dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.phone_update_allow), option -> {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + context.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        context.startActivity(intent);
                    } catch (RuntimeException e) {
                        MessageHelpers.showMessage(context, R.string.phone_update_blocked);
                    }
                }));
                break;
            case NEEDS_TAP:
                dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.phone_update_install, version),
                        option -> PhoneUpdater.installWithTap(context)));
                break;
            case READY:
                dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.phone_update_ready, version), option -> {}));
                break;
            default:
                break;
        }

        dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.check_for_updates), option -> {
            MessageHelpers.showMessage(context, R.string.phone_update_checking);
            new Thread(() -> {
                PhoneUpdater.check(context, true);
                String ready = PhoneUpdater.readyVersion(context);
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> MessageHelpers.showMessage(context,
                        ready != null ? context.getString(R.string.phone_update_ready, ready) : context.getString(R.string.phone_update_none)));
            }, "update-check").start();
        }));

        // Pre-releases: adults only
        if (!ParentGate.isKidsProfile(context)) {
            dialog.appendSingleSwitch(UiOptionItem.from(context.getString(R.string.include_prereleases),
                    option -> UpdateChannels.setIncludePreReleases(context, option.isSelected()),
                    UpdateChannels.isIncludePreReleases(context)));
        }
    }
}
