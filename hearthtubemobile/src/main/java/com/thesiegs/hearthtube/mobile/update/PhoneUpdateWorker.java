package com.thesiegs.hearthtube.mobile.update;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.liskovsoft.smartyoutubetv2.common.utils.phoneupdate.PhoneUpdater;

import java.util.concurrent.TimeUnit;

/**
 * When HearthTube's own update is looked for and installed: a daily check (with a network), a few times a day an
 * install try while the phone is idle, and, while the app's process is alive, a try a minute after the screen goes off.
 * {@link PhoneUpdater} decides; it installs only with the screen off and no call.
 */
public class PhoneUpdateWorker extends Worker {
    private static final String CHECK = "hearthtube_update_check";
    private static final String INSTALL = "hearthtube_update_install";
    private static final String SCREEN_OFF = "hearthtube_update_screen_off";
    private static final String KIND = "kind";
    private static final long AFTER_SCREEN_OFF_MS = 60_000;
    private static boolean sScreenWatch;

    public PhoneUpdateWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        if (CHECK.equals(getInputData().getString(KIND))) {
            PhoneUpdater.check(getApplicationContext(), false);
        }
        PhoneUpdater.installQuietlyIfReady(getApplicationContext());
        return Result.success();
    }

    /** At app start */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        PhoneUpdater.cleanUp(app);
        WorkManager work = WorkManager.getInstance(app);

        work.enqueueUniquePeriodicWork(CHECK, ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(PhoneUpdateWorker.class, 24, TimeUnit.HOURS)
                        .setInputData(new androidx.work.Data.Builder().putString(KIND, CHECK).build())
                        .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .build());
        work.enqueueUniquePeriodicWork(INSTALL, ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(PhoneUpdateWorker.class, 6, TimeUnit.HOURS)
                        .setInputData(new androidx.work.Data.Builder().putString(KIND, INSTALL).build())
                        .setConstraints(new Constraints.Builder().setRequiresDeviceIdle(true).build())
                        .build());

        watchScreen(app);
    }

    /**
     * While the app's process lives: when the screen goes off, a one-off try a minute later (through WorkManager, as
     * Android 14+ freezes a background app's own timers). The screen coming back on cancels it.
     */
    private static synchronized void watchScreen(Context app) {
        if (sScreenWatch) {
            return;
        }
        sScreenWatch = true;

        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                WorkManager work = WorkManager.getInstance(app);
                if (!Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    work.cancelUniqueWork(SCREEN_OFF);
                } else if (PhoneUpdater.readyVersion(app) != null) {
                    work.enqueueUniqueWork(SCREEN_OFF, ExistingWorkPolicy.REPLACE,
                            new OneTimeWorkRequest.Builder(PhoneUpdateWorker.class)
                                    .setInitialDelay(AFTER_SCREEN_OFF_MS, TimeUnit.MILLISECONDS)
                                    .setInputData(new androidx.work.Data.Builder().putString(KIND, SCREEN_OFF).build())
                                    .build());
                }
            }
        }, filter);
    }
}
