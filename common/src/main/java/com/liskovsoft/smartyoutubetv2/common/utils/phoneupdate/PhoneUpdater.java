package com.liskovsoft.smartyoutubetv2.common.utils.phoneupdate;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.UserManager;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;
import com.liskovsoft.smartyoutubetv2.common.utils.ParentGate;
import com.liskovsoft.smartyoutubetv2.common.utils.UpdateApkCheck;
import com.liskovsoft.smartyoutubetv2.common.utils.UpdateChannels;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * HearthTube on phones and tablets updates itself, as on the TVs (Glint, on Google Play, may not install other apps):
 * <ol>
 *   <li>Once a day: read the feed (stable; "latest" too when an adult turned pre-releases on), and when it offers a
 *   newer version, download this phone's APK</li>
 *   <li>Keep it only if it hashes to the digest GitHub reports for the asset, and is HearthTube signed with this app's
 *   key ({@link UpdateApkCheck})</li>
 *   <li>Install it only with the screen off and no call, without a tap once HearthTube installed itself once (Android
 *   12+: the installer of record may update its own app). The first time, it asks for one tap when HearthTube is opened.</li>
 * </ol>
 * "Install unknown apps" off for HearthTube, or blocked by Family Link: it steps down quietly, with a line in About.
 */
@androidx.annotation.RequiresApi(31)
public final class PhoneUpdater {
    private static final String TAG = PhoneUpdater.class.getSimpleName();
    private static final String PREFS = "phone_update";
    private static final String KEY_READY_CODE = "ready_code";
    private static final String KEY_READY_NAME = "ready_name";
    private static final String KEY_CHECKED = "checked_ms";
    private static final String KEY_NEEDS_TAP = "needs_tap";
    private static final String APK = "hearthtube-update.apk";
    private static final long MAX_FEED_BYTES = 256 * 1024;
    private static final long MAX_API_BYTES = 2 * 1024 * 1024;
    private static final long MAX_APK_BYTES = 300L * 1024 * 1024;
    public static final String ACTION_INSTALL_RESULT = "com.thesiegs.hearthtube.UPDATE_INSTALL_RESULT";

    /** What About says */
    public enum State {
        /** Nothing newer, or not checked yet */
        UP_TO_DATE,
        /** Downloaded and checked: installs the next time the screen is off */
        READY,
        /** Downloaded and checked; the first update needs one tap */
        NEEDS_TAP,
        /** "Install unknown apps" is off for HearthTube: a tap opens the setting */
        NOT_ALLOWED,
        /** Family Link (or the device's owner) blocks installing apps: nothing to do but ask a parent */
        BLOCKED
    }

    private PhoneUpdater() {
    }

    public static State state(Context context) {
        if (isBlocked(context)) {
            return State.BLOCKED;
        }

        if (!context.getPackageManager().canRequestPackageInstalls()) {
            return State.NOT_ALLOWED;
        }

        if (readyFile(context) == null) {
            return State.UP_TO_DATE;
        }

        return prefs(context).getBoolean(KEY_NEEDS_TAP, false) || !isOwnInstaller(context) ? State.NEEDS_TAP : State.READY;
    }

    /** The version waiting to install, for About ("2026.12.20"), or null */
    @Nullable
    public static String readyVersion(Context context) {
        return readyFile(context) != null ? prefs(context).getString(KEY_READY_NAME, null) : null;
    }

    /** A restriction (Family Link) forbids installing apps from outside a store */
    public static boolean isBlocked(Context context) {
        UserManager users = (UserManager) context.getSystemService(Context.USER_SERVICE);
        return users != null && (users.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
                || users.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
                || users.hasUserRestriction(UserManager.DISALLOW_INSTALL_APPS));
    }

    /**
     * The daily check, off the main thread: read the feeds, download a newer APK, keep it only if it checks out.
     * Quiet on every failure (offline, GitHub down): the next day tries again.
     *
     * @param force About's "Check for updates now": also when checked today
     */
    public static void check(Context context, boolean force) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = prefs(app);
        long now = System.currentTimeMillis();

        if (!force && now - prefs.getLong(KEY_CHECKED, 0) < 20 * 60 * 60 * 1000L) {
            return;
        }

        if (isBlocked(app)) {
            return; // nothing could install it
        }

        prefs.edit().putLong(KEY_CHECKED, now).apply();

        long installed = installedVersionCode(app);
        PhoneUpdateFeed best = null;

        for (String url : feeds(app)) {
            PhoneUpdateFeed feed = PhoneUpdateFeed.parse(get(url, MAX_FEED_BYTES), Build.SUPPORTED_ABIS);
            if (feed != null && feed.versionCode > installed && (best == null || feed.versionCode > best.versionCode)) {
                best = feed;
            }
        }

        if (best == null) {
            Log.d(TAG, "Up to date (%s)", installed);
            return;
        }

        if (best.versionCode == prefs.getInt(KEY_READY_CODE, 0) && readyFile(app) != null) {
            return; // already downloaded and checked
        }

        download(app, best);
    }

    private static String[] feeds(Context context) {
        // Pre-releases only for an adult who turned them on; a kids profile stays on stable
        boolean latest = UpdateChannels.isIncludePreReleases(context) && !ParentGate.isKidsProfile(context);
        return latest ? new String[] {PhoneUpdateFeed.STABLE, PhoneUpdateFeed.LATEST} : new String[] {PhoneUpdateFeed.STABLE};
    }

    private static void download(Context context, PhoneUpdateFeed feed) {
        String expected = PhoneUpdateDigest.expected(get(PhoneUpdateDigest.API + feed.tag, MAX_API_BYTES), feed.assetName);

        if (expected == null) {
            Log.e(TAG, "GitHub gave no digest for %s: not downloaded", feed.assetName);
            return;
        }

        File temp = new File(context.getCacheDir(), APK + ".part");
        File apk = new File(context.getCacheDir(), APK);
        clear(context);

        Request request = new Request.Builder().url(feed.apkUrl).get().build();
        try (Response response = client().newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null || body.contentLength() > MAX_APK_BYTES) {
                Log.e(TAG, "Can't download %s: HTTP %s", feed.assetName, response.code());
                return;
            }

            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            long total = 0;
            try (InputStream in = body.byteStream(); OutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_APK_BYTES) {
                        throw new IOException("Too big");
                    }
                    sha.update(buffer, 0, read);
                    out.write(buffer, 0, read);
                }
            }

            if (!PhoneUpdateDigest.matches(expected, hex(sha.digest()))) {
                Log.e(TAG, "%s doesn't match GitHub's digest: deleted", feed.assetName);
                temp.delete();
                return;
            }

            if (!UpdateApkCheck.isOurs(context, temp.getAbsolutePath())) {
                Log.e(TAG, "%s isn't HearthTube signed with this app's key: deleted", feed.assetName);
                temp.delete();
                return;
            }

            if (!temp.renameTo(apk)) {
                temp.delete();
                return;
            }

            prefs(context).edit()
                    .putInt(KEY_READY_CODE, feed.versionCode)
                    .putString(KEY_READY_NAME, feed.versionName)
                    .putBoolean(KEY_NEEDS_TAP, false)
                    .apply();
            Log.d(TAG, "Update %s ready", feed.versionName);
        } catch (Exception e) {
            Log.e(TAG, "Download failed: %s", e.getMessage());
            temp.delete();
        }
    }

    /**
     * Without a tap: only when HearthTube is its own installer of record, the screen is off and there's no call.
     *
     * @return true when an install started
     */
    public static boolean installQuietlyIfReady(Context context) {
        Context app = context.getApplicationContext();
        File apk = readyFile(app);

        if (apk == null || state(app) != State.READY) {
            return false;
        }

        PowerManager power = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        AudioManager audio = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);

        if (!isQuietMoment(power != null && power.isInteractive(), audio != null ? audio.getMode() : AudioManager.MODE_IN_CALL)) {
            return false;
        }

        return commit(app, apk, false);
    }

    /** The first update: HearthTube is open, the person tapped "Install": Android shows its own confirmation */
    public static boolean installWithTap(Context context) {
        File apk = readyFile(context.getApplicationContext());
        return apk != null && commit(context.getApplicationContext(), apk, true);
    }

    /** The screen is off and no call is going on (a ringing phone, a call, a video call) */
    static boolean isQuietMoment(boolean screenOn, int audioMode) {
        return !screenOn && audioMode == AudioManager.MODE_NORMAL;
    }

    private static boolean commit(Context context, File apk, boolean userAsked) {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }

        try {
            int id = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(id)) {
                try (InputStream in = new FileInputStream(apk); OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    session.fsync(out);
                }

                Intent result = new Intent(ACTION_INSTALL_RESULT).setPackage(context.getPackageName())
                        .putExtra("user_asked", userAsked);
                PendingIntent sender = PendingIntent.getBroadcast(context, id, result,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                session.commit(sender.getIntentSender());
            }
            Log.d(TAG, "Installing the update (%s)", userAsked ? "asked" : "quietly");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Install failed to start: %s", e.getMessage());
            return false;
        }
    }

    /**
     * The installer's answer (PhoneUpdateResultReceiver): Android wants a tap (the first update), the update failed,
     * or it went in (the app restarts as the new version; nothing to do).
     */
    public static void onInstallResult(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        Context app = context.getApplicationContext();

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            Log.d(TAG, "Android asks for a tap: %s (%s)", intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
                    confirm != null ? confirm.getAction() + " " + confirm.getComponent() + " " + confirm.getPackage() : null);
            if (intent.getBooleanExtra("user_asked", false) && confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                app.startActivity(confirm); // the person is looking: Android's own "Update this app?"
            } else {
                prefs(app).edit().putBoolean(KEY_NEEDS_TAP, true).apply(); // asks when HearthTube is next opened
            }
            return;
        }

        if (status != PackageInstaller.STATUS_SUCCESS) {
            Log.e(TAG, "Update not installed: %s %s", status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        }
    }

    /** At start: an update downloaded earlier that is now installed (or older) goes */
    public static void cleanUp(Context context) {
        Context app = context.getApplicationContext();
        if (prefs(app).getInt(KEY_READY_CODE, 0) <= installedVersionCode(app)) {
            clear(app);
        }
    }

    @Nullable
    private static File readyFile(Context context) {
        File apk = new File(context.getCacheDir(), APK);
        int code = prefs(context).getInt(KEY_READY_CODE, 0);
        return apk.exists() && code > installedVersionCode(context) ? apk : null;
    }

    private static void clear(Context context) {
        new File(context.getCacheDir(), APK).delete();
        prefs(context).edit().remove(KEY_READY_CODE).remove(KEY_READY_NAME).remove(KEY_NEEDS_TAP).apply();
    }

    /** HearthTube installed itself before: Android lets it update itself without asking */
    static boolean isOwnInstaller(Context context) {
        try {
            String installer = context.getPackageManager().getInstallSourceInfo(context.getPackageName()).getInstallingPackageName();
            return context.getPackageName().equals(installer);
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static long installedVersionCode(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return Long.MAX_VALUE;
        }
    }

    @Nullable
    private static String get(String url, long maxBytes) {
        Request request = new Request.Builder().url(url).get().header("Accept", "application/json").build();
        try (Response response = client().newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null || body.contentLength() > maxBytes) {
                return null;
            }
            String text = body.string();
            return text.length() > maxBytes ? null : text;
        } catch (Exception e) {
            Log.d(TAG, "Can't read %s: %s", url, e.getMessage());
            return null;
        }
    }

    /** The app's usual OkHttp setup, without its debug interceptors (as UpdateChannels) */
    private static OkHttpClient client() {
        OkHttpClient.Builder builder = OkHttpManager.instance().getClient().newBuilder();
        builder.interceptors().clear();
        return builder.build();
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        for (byte b : bytes) {
            text.append(String.format("%02x", b));
        }
        return text.toString();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
