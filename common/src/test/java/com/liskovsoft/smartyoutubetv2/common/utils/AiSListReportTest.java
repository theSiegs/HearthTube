package com.liskovsoft.smartyoutubetv2.common.utils;

import org.junit.Test;

import java.net.URLDecoder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AiSListReportTest {
    private static String decode(String text) throws Exception {
        return URLDecoder.decode(text, "UTF-8");
    }

    private static String param(String url, String name) throws Exception {
        for (String part : url.substring(url.indexOf('?') + 1).split("&")) {
            if (part.startsWith(name + "=")) {
                return decode(part.substring(name.length() + 1));
            }
        }
        return null;
    }

    @Test
    public void issueUrlFillsTitleAndBody() throws Exception {
        String url = AiSListReport.issueUrl("@SlopChannel", "UCabcdefghijklmnopqrstuv", "Slop", "dQw4w9WgXcQ", "voiceover",
                AiSListReport.Confidence.MEDIUM);

        assertTrue(url.startsWith("https://github.com/Override92/AiSList/issues/new?template=report-ai-channel.md&"));
        assertFalse(url.contains("+"));
        assertFalse(url.contains(" "));
        assertEquals("Add @SlopChannel to Blocklist", param(url, "title"));
        String body = param(url, "body");
        assertTrue(body, body.contains("Channel: @SlopChannel https://www.youtube.com/@SlopChannel"));
        assertTrue(body, body.contains("Reason: AI voice"));
        assertTrue(body, body.contains("Evidence: https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertTrue(body, body.contains("Confidence: medium"));
        assertTrue("QR-friendly length: " + url.length(), url.length() < 500);
    }

    @Test
    public void issueUrlWithoutHandleOrVideo() throws Exception {
        String url = AiSListReport.issueUrl(null, "UCabcdefghijklmnopqrstuv", "Some Name", null, "music",
                AiSListReport.Confidence.HIGH);

        assertEquals("Add Some Name to Blocklist", param(url, "title"));
        String body = param(url, "body");
        assertTrue(body, body.contains("Channel: https://www.youtube.com/channel/UCabcdefghijklmnopqrstuv"));
        assertTrue(body, body.contains("Evidence: (please add"));
        assertTrue(body, body.contains("Confidence: high"));
        assertTrue(body, body.contains("Reason: AI generated music"));
    }

    @Test
    public void apiBodyIsJson() {
        assertEquals("{\"channel_handle\":\"@a\\\"b\",\"video_url\":\"https://www.youtube.com/watch?v=xyz\",\"username\":\"Anonymous\"}",
                AiSListReport.apiBody("@a\"b", "xyz", "Anonymous"));
        assertEquals("{\"channel_handle\":\"@a\",\"video_url\":\"\",\"username\":\"HearthTube\"}",
                AiSListReport.apiBody("@a", null, "HearthTube"));
    }

    @Test
    public void apiMessageRead() {
        assertEquals("Thanks \"you\"", AiSListReport.apiMessage("{\"ok\":true,\"message\":\"Thanks \\\"you\\\"\"}"));
        assertNull(AiSListReport.apiMessage("{\"ok\":true}"));
        assertNull(AiSListReport.apiMessage(null));
    }

    @Test
    public void outcomes() {
        assertEquals(AiSListReport.Outcome.SENT, AiSListReport.outcome(200));
        assertEquals(AiSListReport.Outcome.SENT, AiSListReport.outcome(201));
        assertEquals(AiSListReport.Outcome.TOO_MANY, AiSListReport.outcome(429));
        assertEquals(AiSListReport.Outcome.REFUSED, AiSListReport.outcome(403));
        assertEquals(AiSListReport.Outcome.OFFLINE, AiSListReport.outcome(502));
        assertEquals(AiSListReport.Outcome.FAILED, AiSListReport.outcome(500));
        assertEquals(AiSListReport.Outcome.FAILED, AiSListReport.outcome(400));
    }

    @Test
    public void handleFromChannelPage() {
        String page = "x\"canonicalBaseUrl\":\"/@Other\",\"vanityChannelUrl\":\"http://www.youtube.com/@YouTube\",y";
        assertEquals("@YouTube", AiSListReport.parseHandle(page));
    }

    @Test
    public void handleAndIdFromWatchPage() {
        String page = "\"ownerProfileUrl\":\"http://www.youtube.com/@RickAstleyYT\",\"externalChannelId\":\"UCuAXFkgsw1L7xaCfnd5JJOw\"";
        assertEquals("@RickAstleyYT", AiSListReport.parseHandle(page));
        assertEquals("UCuAXFkgsw1L7xaCfnd5JJOw", AiSListReport.parseChannelId(page));
    }

    @Test
    public void handleDecodedAndRejected() {
        assertEquals("@caf\u00e9", AiSListReport.parseHandle("\"vanityChannelUrl\":\"http://www.youtube.com/@caf%C3%A9\""));
        assertNull(AiSListReport.parseHandle("no handle here"));
        assertNull(AiSListReport.parseHandle(null));
        assertNull(AiSListReport.normalizeHandle("@"));
        assertNull(AiSListReport.normalizeHandle("two words"));
        assertEquals("@name", AiSListReport.normalizeHandle("name"));
    }

    @Test
    public void recentKeepsLast150CaseInsensitive() {
        AiSListReport.Recent recent = new AiSListReport.Recent();
        for (int i = 0; i < 160; i++) {
            recent.add("@Chan" + i);
        }

        assertEquals(AiSListReport.RECENT_MAX, recent.keys().size());
        assertFalse(recent.contains("@chan0"));
        assertTrue(recent.contains("@CHAN159"));

        AiSListReport.Recent read = AiSListReport.Recent.decode(recent.encode() + "garbage line\n\n");
        assertEquals(AiSListReport.RECENT_MAX, read.keys().size());
        assertTrue(read.contains("@chan10"));
    }

    @Test
    public void recentMovesRepeatToNewest() {
        AiSListReport.Recent recent = new AiSListReport.Recent();
        recent.add("@a");
        recent.add("@b");
        recent.add("@A");
        assertEquals(2, recent.keys().size());
        assertEquals("@a", recent.keys().get(1));
    }
}
