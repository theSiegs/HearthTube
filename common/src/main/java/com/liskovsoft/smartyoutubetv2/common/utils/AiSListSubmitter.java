package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.BuildConfig;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import java.util.HashSet;
import java.util.Set;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * HearthTube: sends a channel to AiSList's review queue through its submission API (what {@link AiSListReport}
 * builds), with the courtesy rules of AiBlock, the maintainer's own add-on: a channel already on either list isn't
 * sent; the last 150 sent aren't sent again; one request at a time per channel; after a 429 or a 403 nothing is sent
 * for a while and nothing retries on its own. Asking first is the caller's part ({@code ReportPresenter}).
 * <p>
 * The username AiSList credits is one fixed name for the app, {@code BuildConfig.AISLIST_USERNAME} (gradle property
 * {@code aislistUsername}); "Anonymous" until one is registered. Nothing about the viewer is sent: a handle, a video
 * link and that name, plus the connection's IP address as any request has.
 */
public final class AiSListSubmitter {
    private static final String TAG = AiSListSubmitter.class.getSimpleName();
    private static final String PREFS = "hearthtube_aislist_submit";
    private static final String RECENT = "recent";
    private static final String WAIT_UNTIL_MS = "wait_until_ms";
    private static final long TOO_MANY_WAIT_MS = 60 * 60 * 1_000L;
    private static final long REFUSED_WAIT_MS = 24 * 60 * 60 * 1_000L;
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final Set<String> sInFlight = new HashSet<>();

    /** What happened, for the message the viewer sees */
    public enum Result {
        SENT,
        /** On AiSList's lists already */
        LISTED,
        /** Sent from here before */
        ALREADY_SENT,
        /** This channel is being sent right now */
        BUSY,
        /** Backing off after a 429 or 403 */
        WAITING,
        TOO_MANY,
        REFUSED,
        OFFLINE,
        /** The channel's handle couldn't be found: the form is the way */
        NO_HANDLE,
        FAILED
    }

    public interface Callback {
        /** On the main thread. {@code message} is the server's own words, when it gave some. */
        void onDone(Result result, Channel channel, String message);
    }

    public interface ChannelCallback {
        /** On the main thread */
        void onResolved(Channel channel);
    }

    /** The channel (and evidence video) a report is about */
    public static final class Channel {
        public final String channelId;
        public final String handle;
        public final String name;
        public final String videoId;

        Channel(String channelId, String handle, String name, String videoId) {
            this.channelId = channelId;
            this.handle = handle;
            this.name = name;
            this.videoId = videoId;
        }
    }

    private AiSListSubmitter() {
    }

    /**
     * Finds the channel's handle (and its ID, for a video card that didn't carry one) off the main thread, then hands
     * back what's known; the handle is null when YouTube didn't say. Uses the card's handle when it has one.
     */
    public static void resolve(Video video, ChannelCallback callback) {
        String videoId = video.hasVideo() ? video.videoId : null;
        String cardHandle = video.author != null && video.author.startsWith("@") ? AiSListReport.normalizeHandle(video.author) : null;
        String name = video.getAuthor();
        String knownId = video.channelId != null && !video.channelId.isEmpty() ? video.channelId : null;

        RxHelper.runAsync(() -> {
            String channelId = knownId;
            String handle = cardHandle;

            if (handle == null && channelId != null) {
                handle = AiSListReport.parseHandle(get(AiSListReport.channelUrl(null, channelId)));
            }

            if ((handle == null || channelId == null) && videoId != null) {
                String page = get(AiSListReport.videoUrl(videoId));
                if (handle == null) {
                    handle = AiSListReport.parseHandle(page);
                }
                if (channelId == null) {
                    channelId = AiSListReport.parseChannelId(page);
                }
            }

            Channel channel = new Channel(channelId, handle, name, videoId);
            Utils.post(() -> callback.onResolved(channel));
        });
    }

    /** Before asking the viewer to confirm: a reason not to send, or null to go ahead */
    public static Result check(Context context, Channel channel) {
        if (channel.handle == null) {
            return Result.NO_HANDLE;
        }

        if (AiSlopList.isListed(channel.channelId)) {
            return Result.LISTED;
        }

        if (recent(context).contains(channel.handle)) {
            return Result.ALREADY_SENT;
        }

        long waitUntil = prefs(context).getLong(WAIT_UNTIL_MS, 0);
        long now = System.currentTimeMillis();

        if (waitUntil > now && waitUntil - now <= REFUSED_WAIT_MS) { // a clock that went back doesn't wait forever
            return Result.WAITING;
        }

        synchronized (sInFlight) {
            if (sInFlight.contains(AiSListReport.key(channel.handle))) {
                return Result.BUSY;
            }
        }

        return null;
    }

    /** Sends it (after the viewer confirmed), checking again first */
    public static void submit(Context context, Channel channel, Callback callback) {
        Context app = context.getApplicationContext();
        Result early = check(app, channel);

        if (early != null) {
            callback.onDone(early, channel, null);
            return;
        }

        String key = AiSListReport.key(channel.handle);

        synchronized (sInFlight) {
            if (!sInFlight.add(key)) {
                callback.onDone(Result.BUSY, channel, null);
                return;
            }
        }

        RxHelper.runAsync(() -> {
            Result result;
            String message = null;

            try {
                String body = AiSListReport.apiBody(channel.handle, channel.videoId, username());
                Request request = new Request.Builder().url(AiSListReport.API_URL)
                        .post(RequestBody.create(JSON, body)).build();

                try (Response response = AiSlopList.client().newCall(request).execute()) {
                    ResponseBody responseBody = response.body();
                    message = AiSListReport.apiMessage(responseBody != null ? responseBody.string() : null);
                    result = toResult(AiSListReport.outcome(response.code()));
                    Log.d(TAG, "Submitted %s: HTTP %s", channel.handle, response.code());
                }
            } catch (Exception e) { // offline, timeout, DNS
                Log.e(TAG, "Can't submit %s: %s", channel.handle, e.getMessage());
                result = Result.FAILED;
            } finally {
                synchronized (sInFlight) {
                    sInFlight.remove(key);
                }
            }

            remember(app, channel, result);
            Result done = result;
            String said = message;
            Utils.post(() -> callback.onDone(done, channel, said));
        });
    }

    private static Result toResult(AiSListReport.Outcome outcome) {
        switch (outcome) {
            case SENT:
                return Result.SENT;
            case TOO_MANY:
                return Result.TOO_MANY;
            case REFUSED:
                return Result.REFUSED;
            case OFFLINE:
                return Result.OFFLINE;
            default:
                return Result.FAILED;
        }
    }

    private static synchronized void remember(Context context, Channel channel, Result result) {
        SharedPreferences prefs = prefs(context);

        if (result == Result.SENT) {
            AiSListReport.Recent recent = recent(context);
            recent.add(channel.handle);
            prefs.edit().putString(RECENT, recent.encode()).apply();
        } else if (result == Result.TOO_MANY || result == Result.REFUSED) {
            long wait = result == Result.TOO_MANY ? TOO_MANY_WAIT_MS : REFUSED_WAIT_MS;
            prefs.edit().putLong(WAIT_UNTIL_MS, System.currentTimeMillis() + wait).apply();
        }
    }

    private static AiSListReport.Recent recent(Context context) {
        return AiSListReport.Recent.decode(prefs(context).getString(RECENT, ""));
    }

    /** A YouTube page, or null; the consent cookie skips the EU consent page */
    private static String get(String url) {
        Request request = new Request.Builder().url(url).header("Cookie", "SOCS=CAI").get().build();

        try (Response response = AiSlopList.client().newCall(request).execute()) {
            ResponseBody body = response.body();
            return response.isSuccessful() && body != null ? body.string() : null;
        } catch (Exception e) {
            Log.e(TAG, "Can't read %s: %s", url, e.getMessage());
            return null;
        }
    }

    static String username() {
        String name = BuildConfig.AISLIST_USERNAME;
        return name == null || name.trim().isEmpty() ? "Anonymous" : name.trim();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
