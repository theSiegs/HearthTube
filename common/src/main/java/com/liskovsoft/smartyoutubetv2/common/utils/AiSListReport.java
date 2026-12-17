package com.liskovsoft.smartyoutubetv2.common.utils;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HearthTube: what "Report…" sends to AiSList (github.com/Override92/AiSList), in plain Java so it is tested apart
 * from Android. Two ways, as {@link AiSListSubmitter} uses them:
 * <ul>
 * <li>its submission API, as AiBlock (the maintainer's own add-on) sends it: {@code POST https://api.aisloplist.com}
 * with {@code channel_handle}, {@code video_url} and {@code username}; the maintainer OK'd a TV app using it in
 * Override92/AiSList#479;</li>
 * <li>its "Report AI Channel" GitHub issue form, opened filled in from a QR code: the fallback when the API fails or
 * the channel has no handle.</li>
 * </ul>
 * Also: the handle from a YouTube page, what an HTTP answer means, and the last submissions not to send again.
 */
public final class AiSListReport {
    public static final String API_URL = "https://api.aisloplist.com";
    private static final String ISSUE_URL = "https://github.com/Override92/AiSList/issues/new";
    private static final String TEMPLATE = "report-ai-channel.md";
    private static final String YOUTUBE = "https://www.youtube.com/";
    /** AiBlock remembers this many of the last submissions and won't send them again */
    public static final int RECENT_MAX = 150;

    /** The AI detail kinds the old reports had, now the form's "reason" */
    public static final String[] REASONS = {"video", "music", "voiceover", "images", "script"};

    public enum Confidence { HIGH, MEDIUM }

    /** What an API answer means for the viewer */
    public enum Outcome {
        SENT,
        /** 429: too many; back off, no automatic retry */
        TOO_MANY,
        /** 403: this connection may not submit (for now); back off */
        REFUSED,
        /** 502: AiSList's submission server is down */
        OFFLINE,
        /** Anything else: offer the form instead */
        FAILED
    }

    private static final Pattern VANITY = Pattern.compile("\"vanityChannelUrl\":\"https?://www\\.youtube\\.com/(@[^\"/?]+)\"");
    private static final Pattern OWNER = Pattern.compile("\"ownerProfileUrl\":\"https?://www\\.youtube\\.com/(@[^\"/?]+)\"");
    private static final Pattern EXTERNAL_ID = Pattern.compile("\"externalChannelId\":\"(UC[A-Za-z0-9_-]{22})\"");

    private AiSListReport() {
    }

    public static Outcome outcome(int httpCode) {
        if (httpCode >= 200 && httpCode < 300) {
            return Outcome.SENT;
        }

        switch (httpCode) {
            case 429:
                return Outcome.TOO_MANY;
            case 403:
                return Outcome.REFUSED;
            case 502:
                return Outcome.OFFLINE;
            default:
                return Outcome.FAILED;
        }
    }

    /** The API's body: {"channel_handle":"@…","video_url":"https://www.youtube.com/watch?v=…","username":"…"} */
    public static String apiBody(String handle, String videoId, String username) {
        return "{\"channel_handle\":" + json(handle) + ",\"video_url\":" + json(videoId != null ? videoUrl(videoId) : "")
                + ",\"username\":" + json(username) + "}";
    }

    /** The "message" in an API answer, if it has one: AiBlock shows it to the user */
    public static String apiMessage(String responseBody) {
        if (responseBody == null) {
            return null;
        }

        Matcher matcher = Pattern.compile("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(responseBody);
        return matcher.find() ? matcher.group(1).replace("\\\"", "\"").replace("\\n", " ").replace("\\\\", "\\") : null;
    }

    /**
     * The GitHub link that opens AiSList's "Report AI Channel" form with the title and body filled in. Its template
     * has only a placeholder body; the body given here replaces it.
     *
     * @param handle "@name", or null when the channel has none (then its /channel/UC… URL and name stand in)
     * @param videoId the evidence; null for a channel report from a card with no video
     */
    public static String issueUrl(String handle, String channelId, String channelName, String videoId, String reason,
                                  Confidence confidence) {
        String who = handle != null ? handle : (channelName != null && !channelName.isEmpty() ? channelName : channelId);
        return ISSUE_URL + "?template=" + TEMPLATE + "&title=" + encode("Add " + who + " to Blocklist")
                + "&body=" + encode(issueBody(handle, channelId, videoId, reason, confidence));
    }

    /** Short on purpose: the whole link has to fit a QR a phone reads off a TV */
    static String issueBody(String handle, String channelId, String videoId, String reason, Confidence confidence) {
        String channel = handle != null ? handle + " " + channelUrl(handle, channelId) : channelUrl(null, channelId);
        String evidence = videoId != null ? videoUrl(videoId) : "(please add a link to one of its videos)";
        return "Channel: " + channel + "\nReason: " + reasonText(reason) + "\nEvidence: " + evidence
                + "\nConfidence: " + (confidence == Confidence.MEDIUM ? "medium" : "high") + "\n\nSent from HearthTube";
    }

    /** The form's wording for the reason, as its template words it (ai voice, generated visuals or scripts, ...) */
    public static String reasonText(String reason) {
        if (reason == null) {
            return "AI generated";
        }

        switch (reason) {
            case "video":
                return "AI generated video";
            case "music":
                return "AI generated music";
            case "voiceover":
                return "AI voice";
            case "images":
                return "AI generated visuals";
            case "script":
                return "AI generated script";
            default:
                return "AI generated";
        }
    }

    public static String channelUrl(String handle, String channelId) {
        return handle != null ? YOUTUBE + handle : YOUTUBE + "channel/" + channelId;
    }

    public static String videoUrl(String videoId) {
        return YOUTUBE + "watch?v=" + videoId;
    }

    /**
     * The channel's handle from a YouTube page: a channel page names it as vanityChannelUrl, a watch page names its
     * channel's as ownerProfileUrl. Percent-escapes (a handle in another script) are decoded. Null when there's none.
     */
    public static String parseHandle(String html) {
        if (html == null) {
            return null;
        }

        for (Pattern pattern : new Pattern[] {VANITY, OWNER}) {
            Matcher matcher = pattern.matcher(html);

            if (matcher.find()) {
                return normalizeHandle(matcher.group(1));
            }
        }

        return null;
    }

    /** A watch page's channel ID, for a video whose card didn't carry one */
    public static String parseChannelId(String html) {
        if (html == null) {
            return null;
        }

        Matcher matcher = EXTERNAL_ID.matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** "@name" as shown, or null for anything that isn't a handle */
    public static String normalizeHandle(String text) {
        if (text == null) {
            return null;
        }

        String handle = text.trim();

        try {
            handle = URLDecoder.decode(handle, "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            // keep it as it was
        }

        if (!handle.startsWith("@")) {
            handle = "@" + handle;
        }

        return handle.length() > 1 && handle.indexOf(' ') < 0 && handle.indexOf('/') < 0 ? handle : null;
    }

    /** How a handle is remembered and compared (AiBlock: lowercase, percent-decoded) */
    public static String key(String handle) {
        String normalized = normalizeHandle(handle);
        return normalized != null ? normalized.toLowerCase(Locale.ROOT) : null;
    }

    /** The last {@link #RECENT_MAX} handles sent, newest last, one per line (as saved) */
    public static final class Recent {
        private final List<String> mKeys = new ArrayList<>();

        public static Recent decode(String text) {
            Recent recent = new Recent();

            if (text != null) {
                for (String line : text.split("\n")) {
                    String key = key(line);

                    if (key != null) {
                        recent.add(key);
                    }
                }
            }

            return recent;
        }

        public String encode() {
            StringBuilder text = new StringBuilder();

            for (String key : mKeys) {
                text.append(key).append('\n');
            }

            return text.toString();
        }

        public boolean contains(String handle) {
            String key = key(handle);
            return key != null && mKeys.contains(key);
        }

        public void add(String handle) {
            String key = key(handle);

            if (key == null) {
                return;
            }

            mKeys.remove(key);
            mKeys.add(key);

            while (mKeys.size() > RECENT_MAX) {
                mKeys.remove(0);
            }
        }

        public List<String> keys() {
            return Collections.unmodifiableList(mKeys);
        }
    }

    private static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String json(String text) {
        if (text == null) {
            return "null";
        }

        StringBuilder out = new StringBuilder("\"");

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);

            switch (c) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
            }
        }

        return out.append('"').toString();
    }
}
