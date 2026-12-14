package com.thesiegs.hearthtube.mobile.ui;

/**
 * How far something over a list (a header, the bars) has moved off with the list's scrolling, in pixels from 0 (all
 * there) to its range (all gone). It moves with the finger instead of on a timer, as in Google's apps:
 * <ul>
 * <li>{@link #UNTIL_TOP}: it scrolls off with the list and comes back only when the list is back at its start (a
 * channel's header);</li>
 * <li>{@link #ANY_UP}: it scrolls off going down and comes back as soon as the list goes up; when the list stops it
 * settles all there or all gone, whichever is nearer (the top chips and the bottom bar).</li>
 * </ul>
 * Plain Java, so it is tested apart from Android.
 */
public final class ScrollFollow {
    public static final int UNTIL_TOP = 0;
    public static final int ANY_UP = 1;

    private final int mMode;
    private int mRange;
    private int mOffset;
    /** UNTIL_TOP: how far the list is from its start (the sum of its scrolls), unbounded */
    private long mScrolled;

    public ScrollFollow(int mode) {
        mMode = mode;
    }

    /** How far it can go: its height (a range of 0 keeps it in place) */
    public void setRange(int range) {
        mRange = Math.max(0, range);
        mOffset = mMode == UNTIL_TOP ? (int) Math.min(mRange, mScrolled) : Math.min(mOffset, mRange);
    }

    public int getRange() {
        return mRange;
    }

    /** 0 (all there) .. range (all gone) */
    public int getOffset() {
        return mOffset;
    }

    /** 0 (all there) .. 1 (all gone) */
    public float getFraction() {
        return mRange == 0 ? 0 : mOffset / (float) mRange;
    }

    /**
     * The list scrolled by dy (positive: down the list); atTop when it is at its start. Returns true when the offset
     * changed.
     */
    public boolean onScrolled(int dy, boolean atTop) {
        int before = mOffset;

        if (atTop) {
            mScrolled = 0;
            mOffset = 0;
        } else if (mMode == UNTIL_TOP) {
            mScrolled = Math.max(0, mScrolled + dy);
            mOffset = (int) Math.min(mRange, mScrolled);
        } else {
            mOffset = Math.max(0, Math.min(mRange, mOffset + dy));
        }

        return mOffset != before;
    }

    /** The list stopped: where it settles (ANY_UP: all there or all gone; UNTIL_TOP stays where the list put it) */
    public int settleTarget() {
        if (mMode == ANY_UP && mOffset > 0 && mOffset < mRange) {
            return mOffset * 2 >= mRange ? mRange : 0;
        }

        return mOffset;
    }

    /** Set from outside: a settle animation's end, a jump down the list (all gone), back on screen (all there) */
    public void setOffset(int offset) {
        mOffset = Math.max(0, Math.min(mRange, offset));
        // A jump down the list: it counts as scrolled at least this far
        mScrolled = offset >= mRange ? Math.max(mScrolled, Integer.MAX_VALUE) : mOffset;
    }
}
