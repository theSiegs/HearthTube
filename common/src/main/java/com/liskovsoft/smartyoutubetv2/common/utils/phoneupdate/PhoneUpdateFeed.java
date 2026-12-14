package com.liskovsoft.smartyoutubetv2.common.utils.phoneupdate;

import com.liskovsoft.smartyoutubetv2.common.utils.UpdateFeedPicker;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HearthTube on phones and tablets: what its update feed offers (no Android here, unit tested). The feed is the TV
 * app's format, written by release.ps1 next to the TV's on the same tags: "stable" always, "latest" when an adult turns
 * pre-releases on. {"package": {"downloadUrlList": [...], "downloadUrlList_arm64-v8a": [...]}, "2026.12.14": {"versionCode": ...}}
 */
public final class PhoneUpdateFeed {
    public static final String FEED_NAME = "hearthtube-mobile.json";
    public static final String STABLE = "https://github.com/theSiegs/HearthTube/releases/download/stable/" + FEED_NAME;
    public static final String LATEST = "https://github.com/theSiegs/HearthTube/releases/download/latest/" + FEED_NAME;
    /** Only release assets of HearthTube's own repository, over HTTPS */
    private static final String ASSET_PREFIX = "https://github.com/theSiegs/HearthTube/releases/download/";
    private static final Pattern VERSION_NAME = Pattern.compile("\"([0-9][0-9.]*[0-9])\"\\s*:\\s*\\{[^{}]*\"versionCode\"");

    public final int versionCode;
    public final String versionName;
    /** The APK for this phone's processor, or the universal one */
    public final String apkUrl;
    /** The release tag the APK is on ("stable", "latest"), for its digest */
    public final String tag;
    /** The APK's file name on the release */
    public final String assetName;

    private PhoneUpdateFeed(int versionCode, String versionName, String apkUrl, String tag, String assetName) {
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.apkUrl = apkUrl;
        this.tag = tag;
        this.assetName = assetName;
    }

    /**
     * @param abis the phone's processor types, best first (Build.SUPPORTED_ABIS)
     * @return what the feed offers, or null when it isn't a feed with an APK of HearthTube's own releases
     */
    public static PhoneUpdateFeed parse(String json, String[] abis) {
        int versionCode = UpdateFeedPicker.newestVersionCode(json);

        if (versionCode <= 0) {
            return null;
        }

        String url = null;
        if (abis != null) {
            for (String abi : abis) {
                url = firstUrl(json, "downloadUrlList_" + abi);
                if (url != null) {
                    break;
                }
            }
        }
        if (url == null) {
            url = firstUrl(json, "downloadUrlList");
        }

        if (url == null || !url.startsWith(ASSET_PREFIX) || url.contains("..")) {
            return null;
        }

        String rest = url.substring(ASSET_PREFIX.length()); // tag/name.apk
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1 || rest.indexOf('/', slash + 1) != -1
                || !rest.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            return null;
        }

        Matcher name = VERSION_NAME.matcher(json);
        return new PhoneUpdateFeed(versionCode, name.find() ? name.group(1) : String.valueOf(versionCode), url,
                rest.substring(0, slash), rest.substring(slash + 1));
    }

    private static String firstUrl(String json, String key) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[\\s*\"([^\"]+)\"").matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }
}
