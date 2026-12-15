package com.liskovsoft.smartyoutubetv2.common.utils.phoneupdate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PhoneUpdateTest {
    private static final String BASE = "https://github.com/theSiegs/HearthTube/releases/download/stable/";
    private static final String FEED = "{\n  \"package\": {\n    \"downloadUrlList\": [\"" + BASE + "hearthtube-mobile_universal.apk\"],\n"
            + "    \"downloadUrlList_arm64-v8a\": [\"" + BASE + "hearthtube-mobile_arm64-v8a.apk\"]\n  },\n"
            + "  \"2026.12.20\": {\"versionCode\": 26122000, \"changelog\": [\"Fixes\"]}\n}";
    private static final String HEX = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    public void picksThisPhonesApkElseTheUniversalOne() {
        PhoneUpdateFeed feed = PhoneUpdateFeed.parse(FEED, new String[] {"arm64-v8a", "armeabi-v7a"});
        assertEquals(26122000, feed.versionCode);
        assertEquals("2026.12.20", feed.versionName);
        assertEquals("stable", feed.tag);
        assertEquals("hearthtube-mobile_arm64-v8a.apk", feed.assetName);

        feed = PhoneUpdateFeed.parse(FEED, new String[] {"x86_64"});
        assertEquals("hearthtube-mobile_universal.apk", feed.assetName);
    }

    @Test
    public void refusesApksFromAnywhereElse() {
        assertNull(PhoneUpdateFeed.parse(FEED.replace(BASE, "https://example.com/stable/"), new String[] {"arm64-v8a"}));
        assertNull(PhoneUpdateFeed.parse(FEED.replace(BASE, "http://github.com/theSiegs/HearthTube/releases/download/stable/"), null));
        assertNull(PhoneUpdateFeed.parse(FEED.replace("stable/", "stable/../x/"), new String[] {"arm64-v8a"}));
        assertNull(PhoneUpdateFeed.parse("{\"package\": {}}", null));
        assertNull(PhoneUpdateFeed.parse("not a feed", null));
    }

    @Test
    public void readsGitHubsDigestForTheAsset() {
        String release = "{\"tag_name\":\"stable\",\"assets\":[{\"name\":\"hearthtube_universal.apk\",\"digest\":\"sha256:" + HEX.replace('0', 'f')
                + "\"},{\"url\":\"x\",\"name\":\"hearthtube-mobile_arm64-v8a.apk\",\"size\":1,\"digest\":\"sha256:" + HEX.toUpperCase() + "\"}]}";
        assertEquals(HEX, PhoneUpdateDigest.expected(release, "hearthtube-mobile_arm64-v8a.apk"));
        assertNull(PhoneUpdateDigest.expected(release, "hearthtube-mobile_x86.apk"));
        assertNull(PhoneUpdateDigest.expected("{\"assets\":[{\"name\":\"a.apk\",\"digest\":null}]}", "a.apk"));
    }

    @Test
    public void digestsMustMatchExactly() {
        assertTrue(PhoneUpdateDigest.matches(HEX, HEX.toUpperCase()));
        assertFalse(PhoneUpdateDigest.matches(HEX, HEX.replace('a', 'b')));
        assertFalse(PhoneUpdateDigest.matches(null, HEX));
        assertFalse(PhoneUpdateDigest.matches("abc", "abc"));
    }

    @Test
    public void installsOnlyWithScreenOffAndNoCall() {
        assertTrue(PhoneUpdater.isQuietMoment(false, android.media.AudioManager.MODE_NORMAL));
        assertFalse(PhoneUpdater.isQuietMoment(true, android.media.AudioManager.MODE_NORMAL));
        assertFalse(PhoneUpdater.isQuietMoment(false, android.media.AudioManager.MODE_IN_CALL));
        assertFalse(PhoneUpdater.isQuietMoment(false, android.media.AudioManager.MODE_RINGTONE));
        assertFalse(PhoneUpdater.isQuietMoment(false, android.media.AudioManager.MODE_IN_COMMUNICATION));
    }
}
