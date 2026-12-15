package com.liskovsoft.smartyoutubetv2.common.utils.phoneupdate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HearthTube on phones: the APK must hash to the SHA-256 GitHub itself reports for the release asset (its API's
 * "digest", "sha256:..."), on top of the signing check ({@link com.liskovsoft.smartyoutubetv2.common.utils.UpdateApkCheck}).
 * No digest from GitHub: no update (it fails closed). No Android here, unit tested.
 */
public final class PhoneUpdateDigest {
    public static final String API = "https://api.github.com/repos/theSiegs/HearthTube/releases/tags/";
    private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");

    private PhoneUpdateDigest() {
    }

    /**
     * @param releaseJson the GitHub API's answer for the release (…/releases/tags/&lt;tag&gt;)
     * @return the asset's SHA-256 in lower-case hex, or null when GitHub gave none
     */
    public static String expected(String releaseJson, String assetName) {
        if (releaseJson == null || assetName == null) {
            return null;
        }

        // Each asset object: "name": "...", ... "digest": "sha256:..." (order inside the object varies)
        Matcher assets = Pattern.compile("\\{[^{}]*\"name\"\\s*:\\s*\"" + Pattern.quote(assetName) + "\"[^{}]*\\}").matcher(releaseJson);

        while (assets.find()) {
            Matcher digest = Pattern.compile("\"digest\"\\s*:\\s*\"sha256:([0-9a-fA-F]{64})\"").matcher(assets.group());
            if (digest.find()) {
                return digest.group(1).toLowerCase(Locale.ROOT);
            }
        }

        return null;
    }

    public static boolean matches(String expected, String actualHex) {
        return expected != null && actualHex != null && SHA256.matcher(expected).matches()
                && expected.equals(actualHex.toLowerCase(Locale.ROOT));
    }
}
