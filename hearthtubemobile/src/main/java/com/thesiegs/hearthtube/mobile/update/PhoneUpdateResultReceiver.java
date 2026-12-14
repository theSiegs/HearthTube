package com.thesiegs.hearthtube.mobile.update;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.liskovsoft.smartyoutubetv2.common.utils.phoneupdate.PhoneUpdater;

/** Android's installer reports on HearthTube's own update here (an explicit, unexported broadcast) */
public class PhoneUpdateResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        PhoneUpdater.onInstallResult(context, intent);
    }
}
