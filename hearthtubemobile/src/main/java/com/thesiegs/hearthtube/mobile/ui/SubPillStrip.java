package com.thesiegs.hearthtube.mobile.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;

import java.util.ArrayList;
import java.util.List;

/**
 * The strip of sub-pills under a screen's top bar, like the TV's strip under its tabs: one pill per titled row of the
 * {@link VideoGrid} it belongs to (Ambiance: Fireplace, Rain; a channel: Videos, Playlists; a search's shelves), a
 * channel's circle in Subscriptions. The picked one is white (a circle has a ring in the accent) and the grid shows its
 * row. It is shown only while the grid has two or more rows. Every screen with a grid uses this one.
 */
@SuppressLint("ViewConstructor") // made in code, with the grid it belongs to
public class SubPillStrip extends HorizontalScrollView {
    /** A long press on a pill (a channel's circle opens its menu); true when it was handled */
    public interface LongPress {
        boolean onLongPress(VideoRows.Pill pill);
    }

    /** "View channel" beside a picked circle: open that channel's page; false when the circle is not a channel */
    public interface OpenChannel {
        boolean canOpen(VideoRows.Pill pill);
        void open(VideoRows.Pill pill);
    }

    private final VideoGrid mGrid;
    @Nullable
    private final LongPress mLongPress;
    private final LinearLayout mBar;
    private final List<View> mViews = new ArrayList<>();
    private List<VideoRows.Pill> mPills = new ArrayList<>();
    /** A picked channel's circle gets a "View channel" pill beside it, when this is set */
    @Nullable
    private OpenChannel mOpenChannel;
    @Nullable
    private TextView mOpenChip;
    private String mSignature;

    public SubPillStrip(Context context, VideoGrid grid, @Nullable LongPress longPress) {
        super(context);
        mGrid = grid;
        mLongPress = longPress;

        setHorizontalScrollBarEnabled(false);
        setVisibility(GONE);

        mBar = new LinearLayout(context);
        mBar.setOrientation(LinearLayout.HORIZONTAL);
        mBar.setGravity(Gravity.CENTER_VERTICAL);
        mBar.setPadding(dp(8), 0, dp(8), dp(8));
        addView(mBar);

        grid.setStripListener(this::show);
    }

    public void setOpenChannel(@Nullable OpenChannel openChannel) {
        mOpenChannel = openChannel;
    }

    private void show(List<VideoRows.Pill> pills, int selected) {
        if (pills.isEmpty()) {
            setVisibility(GONE);
            mBar.removeAllViews();
            mViews.clear();
            mPills = new ArrayList<>();
            mSignature = null;
            return;
        }

        String signature = signatureOf(pills);
        setVisibility(VISIBLE);
        mPills = new ArrayList<>(pills);

        // Rows arrive one after another while a section loads: rebuild only when the pills are different, and keep the place
        if (!signature.equals(mSignature)) {
            mSignature = signature;
            int scrollX = getScrollX();
            mBar.removeAllViews();
            mViews.clear();

            for (int i = 0; i < pills.size(); i++) {
                View view = createPill(pills.get(i), i);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMargins(dp(4), 0, dp(pills.get(i).iconUrl != null ? 8 : 4), 0);
                mViews.add(view);
                mBar.addView(view, params);
            }

            post(() -> scrollTo(scrollX, 0));
        }

        style(selected);
        placeOpenChip(selected);
    }

    /** The "View channel" pill goes right after the picked circle, so it is next to what it opens */
    private void placeOpenChip(int selected) {
        if (mOpenChip != null && mOpenChip.getParent() != null) {
            mBar.removeView(mOpenChip);
        }

        if (mOpenChannel == null || selected < 0 || selected >= mPills.size() || selected >= mViews.size()) {
            return;
        }

        VideoRows.Pill pill = mPills.get(selected);

        if (pill.iconUrl == null || !mOpenChannel.canOpen(pill)) {
            return;
        }

        if (mOpenChip == null) {
            mOpenChip = new TextView(getContext());
            mOpenChip.setText(com.thesiegs.hearthtube.mobile.R.string.channel_open);
            mOpenChip.setTextSize(13);
            mOpenChip.setSingleLine(true);
            mOpenChip.setPadding(dp(14), dp(6), dp(14), dp(6));
            mOpenChip.setGravity(Gravity.CENTER);
            HearthLook.chip(mOpenChip, true);
        }

        VideoRows.Pill target = pill;
        mOpenChip.setOnClickListener(v -> mOpenChannel.open(target));
        int index = mBar.indexOfChild(mViews.get(selected)) + 1;
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        params.setMargins(0, 0, dp(8), dp(18)); // level with the circle, above its name
        params.gravity = Gravity.CENTER_VERTICAL;
        mBar.addView(mOpenChip, index, params);
    }

    /** What the pills look like: a change in it rebuilds them, the same pills picked differently only restyle them */
    static String signatureOf(List<VideoRows.Pill> pills) {
        StringBuilder signature = new StringBuilder();

        for (VideoRows.Pill pill : pills) {
            signature.append(pill.title).append('|').append(pill.iconUrl != null).append(';');
        }

        return signature.toString();
    }

    private View createPill(VideoRows.Pill pill, int index) {
        if (pill.iconUrl == null) {
            TextView text = new TextView(getContext());
            text.setText(pill.title);
            text.setTextSize(13);
            text.setSingleLine(true);
            text.setPadding(dp(12), dp(6), dp(12), dp(6));
            text.setMinHeight(dp(48)); // a finger's size, whatever the font size
            text.setGravity(Gravity.CENTER);
            HearthLook.chip(text, false);
            text.setOnClickListener(v -> mGrid.selectRow(index));
            return text;
        }

        // A channel in Subscriptions: its picture in a circle with its name, like the TV's circles
        LinearLayout circle = new LinearLayout(getContext());
        circle.setOrientation(LinearLayout.VERTICAL);
        circle.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout ring = new FrameLayout(getContext());
        ring.setPadding(dp(3), dp(3), dp(3), dp(3));
        ImageView image = new ImageView(getContext());
        if (Images.canLoad(getContext())) {
            Glide.with(getContext()).load(pill.iconUrl).apply(RequestOptions.circleCropTransform()).into(image);
        }
        ring.addView(image, new FrameLayout.LayoutParams(dp(48), dp(48)));
        // Sized: a vertical list stretches a view added without a size to its full width, and the ring turns oval
        circle.addView(ring, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView name = new TextView(getContext());
        name.setText(pill.title);
        name.setTextSize(11);
        name.setTextColor(android.graphics.Color.WHITE);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setMaxWidth(dp(64));
        HearthLook.textShadow(name);
        circle.addView(name);

        circle.setOnClickListener(v -> mGrid.selectRow(index));
        circle.setOnLongClickListener(v -> mLongPress != null && mLongPress.onLongPress(pill));
        return circle;
    }

    /** The picked pill is white (a circle has a ring in the accent); the others are dark glass */
    private void style(int selected) {
        for (int i = 0; i < mViews.size(); i++) {
            View view = mViews.get(i);

            if (view instanceof TextView) {
                HearthLook.chip((TextView) view, i == selected);
            } else if (view instanceof LinearLayout) {
                HearthLook.circleRing(((LinearLayout) view).getChildAt(0), i == selected);
            }
        }
    }

    private int dp(int dp) {
        return HearthLook.dp(getContext(), dp);
    }
}
