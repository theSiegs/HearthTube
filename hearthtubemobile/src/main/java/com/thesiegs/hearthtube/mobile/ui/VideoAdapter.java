package com.thesiegs.hearthtube.mobile.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.os.Parcelable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.AiSlopList;
import com.thesiegs.hearthtube.mobile.R;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Header texts (Strings), video cards and shelves (a title over larger cards that scroll sideways, ending in a "See
 * more" card), one list for the phone's and tablet's grid
 */
public class VideoAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    public interface Listener {
        void onClick(Video video);
        void onLongClick(Video video);
        /** The channel name under a card was tapped: its page */
        void onAuthorClick(Video video);
        /** A shelf's "See more" card: the whole row */
        void onMore(VideoRows.Shelf shelf);
    }

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_VIDEO = 1;
    private static final int TYPE_SHELF = 2;

    private final Listener mListener;
    private final List<Object> mItems = new ArrayList<>();
    /** The shelves' cards come from one pool: a shelf scrolling into view takes the cards another one left */
    private final RecyclerView.RecycledViewPool mShelfCards = new RecyclerView.RecycledViewPool();
    /** Where each shelf was scrolled to, by its key, so a shelf scrolled away and back is where it was left */
    private final Map<Object, Parcelable> mShelfPositions = new HashMap<>();

    public VideoAdapter(Listener listener) {
        mListener = listener;
        mShelfCards.setMaxRecycledViews(ShelfAdapter.TYPE_CARD, 12);
    }

    /**
     * Only what changed is redrawn: a next page adds its cards below, and the cards already on screen (and the shelves'
     * pictures) stay as they are instead of all being bound again mid-scroll
     */
    public void setItems(List<Object> items) {
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new ItemDiff(new ArrayList<>(mItems), items), false);
        mItems.clear();
        mItems.addAll(items);
        diff.dispatchUpdatesTo(this);
    }

    public boolean isHeader(int position) {
        return position >= 0 && position < mItems.size() && mItems.get(position) instanceof String;
    }

    /** A header or a shelf: as wide as the list, whatever the number of columns */
    public boolean isFullWidth(int position) {
        return isHeader(position) || (position >= 0 && position < mItems.size() && mItems.get(position) instanceof VideoRows.Shelf);
    }

    public Video lastVideo() {
        for (int i = mItems.size() - 1; i >= 0; i--) {
            Object item = mItems.get(i);

            if (item instanceof Video) {
                return (Video) item;
            }

            if (item instanceof VideoRows.Shelf && !((VideoRows.Shelf) item).videos.isEmpty()) {
                List<Video> videos = ((VideoRows.Shelf) item).videos;
                return videos.get(videos.size() - 1);
            }
        }

        return null;
    }

    public int indexOf(Video video) {
        for (int i = 0; i < mItems.size(); i++) {
            Object item = mItems.get(i);

            if (item.equals(video) || (item instanceof VideoRows.Shelf && ((VideoRows.Shelf) item).videos.contains(video))) {
                return i;
            }
        }

        return -1;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @Override
    public int getItemViewType(int position) {
        Object item = mItems.get(position);
        return item instanceof String ? TYPE_HEADER : item instanceof VideoRows.Shelf ? TYPE_SHELF : TYPE_VIDEO;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Context context = parent.getContext();

        if (viewType == TYPE_HEADER) {
            return new RecyclerView.ViewHolder(newHeader(context)) {};
        }

        if (viewType == TYPE_SHELF) {
            LinearLayout shelf = new LinearLayout(context);
            shelf.setOrientation(LinearLayout.VERTICAL);
            shelf.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView title = newHeader(context);
            shelf.addView(title);

            RecyclerView cards = new RecyclerView(context);
            LinearLayoutManager layout = new LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false);
            layout.setRecycleChildrenOnDetach(true); // off screen, its cards go back to the shared pool
            cards.setLayoutManager(layout);
            cards.setRecycledViewPool(mShelfCards);
            cards.setItemAnimator(null);
            cards.setClipToPadding(false);
            cards.setPadding(dp(context, 4), 0, dp(context, 4), 0);
            cards.addOnItemTouchListener(new AxisLock(context));
            ShelfAdapter adapter = new ShelfAdapter(mListener);
            cards.setAdapter(adapter);
            shelf.addView(cards, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new ShelfHolder(shelf, title, cards, adapter);
        }

        return newCard(context, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = mItems.get(position);

        if (item instanceof String) {
            ((TextView) holder.itemView).setText((String) item);
            return;
        }

        if (item instanceof VideoRows.Shelf) {
            VideoRows.Shelf shelf = (VideoRows.Shelf) item;
            ShelfHolder holderOf = (ShelfHolder) holder;
            holderOf.title.setText(shelf.title);
            holderOf.title.setVisibility(shelf.title == null || shelf.title.isEmpty() ? View.GONE : View.VISIBLE);
            boolean sameShelf = holderOf.key != null && holderOf.key.equals(shelf.key);

            if (!sameShelf) {
                saveShelfPosition(holderOf);
            }

            holderOf.key = shelf.key;
            holderOf.adapter.set(shelf);

            if (!sameShelf) {
                Parcelable saved = mShelfPositions.get(shelf.key);
                RecyclerView.LayoutManager layout = holderOf.cards.getLayoutManager();

                if (saved != null && layout != null) {
                    layout.onRestoreInstanceState(saved);
                } else {
                    holderOf.cards.scrollToPosition(0);
                }
            }
            return;
        }

        bindCard((VideoHolder) holder, (Video) item, mListener);
    }

    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
        clearImage(holder);

        if (holder instanceof ShelfHolder) {
            saveShelfPosition((ShelfHolder) holder);
        }
    }

    private void saveShelfPosition(ShelfHolder holder) {
        RecyclerView.LayoutManager layout = holder.cards.getLayoutManager();

        if (holder.key != null && layout != null) {
            mShelfPositions.put(holder.key, layout.onSaveInstanceState());
        }
    }

    private static void clearImage(RecyclerView.ViewHolder holder) {
        if (holder instanceof VideoHolder) {
            Glide.with(((VideoHolder) holder).image).clear(((VideoHolder) holder).image);
        }
    }

    private static TextView newHeader(Context context) {
        TextView header = new TextView(context);
        header.setTextColor(Color.WHITE);
        header.setTextSize(20);
        header.setTypeface(HearthLook.medium());
        HearthLook.textShadow(header);
        header.setPadding(dp(context, 8), dp(context, 16), dp(context, 8), dp(context, 4));
        header.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return header;
    }

    /** A card as wide as {@code width} (a pixel size, or MATCH_PARENT in the grid) */
    private static VideoHolder newCard(Context context, int width) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 8));
        card.setLayoutParams(new RecyclerView.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));

        // The thumbnail has rounded corners like the TV's cards; a "Likely AI" pill floats in its top left corner
        FrameLayout thumb = new FrameLayout(context);
        ImageView image = new AspectImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackgroundColor(0xFF202020);
        thumb.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int radius = dp(context, 12);
        thumb.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        thumb.setClipToOutline(true);

        TextView aiLabel = new TextView(context);
        aiLabel.setText(com.liskovsoft.smartyoutubetv2.common.R.string.ai_label);
        aiLabel.setTextSize(11);
        aiLabel.setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2));
        HearthLook.aiLabel(aiLabel);
        FrameLayout.LayoutParams aiParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        aiParams.setMargins(dp(context, 8), dp(context, 8), 0, 0);
        thumb.addView(aiLabel, aiParams);
        card.addView(thumb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(context);
        title.setTextColor(Color.WHITE);
        title.setTextSize(14);
        title.setTypeface(HearthLook.medium());
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(dp(context, 2), dp(context, 6), 0, 0);
        HearthLook.textShadow(title);
        text.addView(title);

        TextView author = new TextView(context);
        author.setTextColor(0xFFC8C8C8);
        author.setTextSize(12);
        author.setMaxLines(1);
        author.setEllipsize(TextUtils.TruncateAt.END);
        author.setPadding(dp(context, 2), dp(context, 4), dp(context, 8), dp(context, 6));
        HearthLook.textShadow(author);
        text.addView(author);

        // Under the picture: the texts, and a ⋮ that opens the card's menu (as a long press does), as on YouTube
        LinearLayout below = new LinearLayout(context);
        below.setOrientation(LinearLayout.HORIZONTAL);
        below.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView more = new ImageView(context);
        more.setImageResource(R.drawable.ic_more_vert);
        more.setContentDescription(context.getString(R.string.card_more));
        more.setPadding(dp(context, 8), dp(context, 8), dp(context, 2), dp(context, 8));
        // The icon's own alpha: a view alpha would draw every card's ⋮ through an extra offscreen layer each frame
        more.setImageAlpha(217);
        more.setBackgroundResource(selectableBorderless(context));
        below.addView(more, new LinearLayout.LayoutParams(dp(context, 34), dp(context, 40)));
        card.addView(below, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return new VideoHolder(card, image, aiLabel, title, author, more);
    }

    private static void bindCard(VideoHolder card, Video video, Listener listener) {
        card.title.setText(video.getTitle());
        card.author.setText(video.getAuthor());
        // The channel's name opens the channel (a long press still belongs to the card: its menu)
        boolean hasChannel = video.getAuthor() != null && ChannelPresenter.canOpenChannel(video);
        card.author.setClickable(hasChannel);
        card.author.setOnClickListener(hasChannel ? v -> listener.onAuthorClick(video) : null);
        card.author.setOnLongClickListener(hasChannel ? v -> card.itemView.performLongClick() : null);
        card.aiLabel.setVisibility(AiSlopList.isLabeled(video) ? View.VISIBLE : View.GONE);
        Glide.with(card.image).load(video.getCardImageUrl()).into(card.image);
        card.itemView.setOnClickListener(v -> listener.onClick(video));
        card.itemView.setOnLongClickListener(v -> {
            listener.onLongClick(video);
            return true;
        });
        card.more.setOnClickListener(v -> listener.onLongClick(video));
    }

    private static int selectableBorderless(Context context) {
        android.util.TypedValue value = new android.util.TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true);
        return value.resourceId;
    }

    private static int dp(Context context, int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** A shelf's card: wide on a phone (the next one peeks in from the side), a set size on a tablet */
    private static int shelfCardWidth(Context context) {
        int screen = context.getResources().getDisplayMetrics().widthPixels;
        return Math.min(dp(context, 340), (int) (screen * 0.82f));
    }

    /** The cards of one shelf and, after them, a "See more" card */
    private static final class ShelfAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        static final int TYPE_CARD = 0;
        private static final int TYPE_MORE = 1;

        private final Listener mListener;
        private VideoRows.Shelf mShelf;

        ShelfAdapter(Listener listener) {
            mListener = listener;
        }

        void set(VideoRows.Shelf shelf) {
            boolean same = mShelf != null && ItemDiff.sameShelf(mShelf, shelf);
            mShelf = shelf;

            if (!same) {
                notifyDataSetChanged();
            }
        }

        @Override
        public int getItemCount() {
            return mShelf == null ? 0 : mShelf.videos.size() + 1;
        }

        @Override
        public int getItemViewType(int position) {
            return position < mShelf.videos.size() ? TYPE_CARD : TYPE_MORE;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Context context = parent.getContext();
            int width = shelfCardWidth(context);

            if (viewType == TYPE_CARD) {
                return newCard(context, width);
            }

            // The same shape as a card's picture, so it reads as the next card in the row
            FrameLayout more = new FrameLayout(context);
            more.setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 8));
            more.setLayoutParams(new RecyclerView.LayoutParams(width / 2, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView label = new TextView(context);
            label.setText(R.string.see_more);
            label.setTextSize(16);
            label.setGravity(Gravity.CENTER);
            label.setMinHeight(width * 9 / 16);
            HearthLook.glassButton(label);
            more.addView(label, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerView.ViewHolder(more) {};
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (position < mShelf.videos.size()) {
                bindCard((VideoHolder) holder, mShelf.videos.get(position), mListener);
            } else {
                VideoRows.Shelf shelf = mShelf;
                holder.itemView.setOnClickListener(v -> mListener.onMore(shelf));
            }
        }

        @Override
        public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
            clearImage(holder);
        }
    }

    private static final class ShelfHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final RecyclerView cards;
        final ShelfAdapter adapter;
        /** The shelf it shows ({@link VideoRows.Shelf#key}), null before the first */
        Object key;

        ShelfHolder(View itemView, TextView title, RecyclerView cards, ShelfAdapter adapter) {
            super(itemView);
            this.title = title;
            this.cards = cards;
            this.adapter = adapter;
        }
    }

    /**
     * A drag that starts on a shelf belongs to the shelf when it goes more sideways than up or down, and to the page
     * when it goes more up or down, as in Google's apps. Without it the page took any drag that moved its touch slop
     * up or down before the shelf saw the sideways part: a swipe along a shelf only 20 degrees off level scrolled the
     * page instead.
     */
    static final class AxisLock implements RecyclerView.OnItemTouchListener {
        private final int mSlop;
        private float mDownX;
        private float mDownY;
        private boolean mDecided;
        private boolean mPageOwns;

        AxisLock(Context context) {
            mSlop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
        }

        @Override
        public boolean onInterceptTouchEvent(@NonNull RecyclerView shelf, @NonNull android.view.MotionEvent event) {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    mDownX = event.getX();
                    mDownY = event.getY();
                    mDecided = false;
                    mPageOwns = false;
                    // Until the drag shows its direction, the page waits
                    shelf.getParent().requestDisallowInterceptTouchEvent(true);
                    break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (!mDecided) {
                        float dx = Math.abs(event.getX() - mDownX);
                        float dy = Math.abs(event.getY() - mDownY);

                        if (dx > mSlop || dy > mSlop) {
                            mDecided = true;
                            mPageOwns = pageOwns(dx, dy);

                            if (mPageOwns) {
                                shelf.getParent().requestDisallowInterceptTouchEvent(false);
                            }
                        }
                    }
                    break;
                default:
                    break;
            }

            // Up or down: the shelf keeps still (the page takes the drag on the next move)
            return mPageOwns;
        }

        @Override
        public void onTouchEvent(@NonNull RecyclerView shelf, @NonNull android.view.MotionEvent event) {
        }

        @Override
        public void onRequestDisallowInterceptTouchEvent(boolean disallow) {
        }

        /** More up or down than sideways: the page's */
        static boolean pageOwns(float dx, float dy) {
            return dy > dx;
        }
    }

    /** Which items are the same (a video, a header, a shelf by its key) and whether one has to be drawn again */
    static final class ItemDiff extends DiffUtil.Callback {
        private final List<Object> mOld;
        private final List<Object> mNew;

        ItemDiff(List<Object> oldItems, List<Object> newItems) {
            mOld = oldItems;
            mNew = newItems;
        }

        @Override
        public int getOldListSize() {
            return mOld.size();
        }

        @Override
        public int getNewListSize() {
            return mNew.size();
        }

        @Override
        public boolean areItemsTheSame(int oldPosition, int newPosition) {
            return sameItem(mOld.get(oldPosition), mNew.get(newPosition));
        }

        @Override
        public boolean areContentsTheSame(int oldPosition, int newPosition) {
            Object before = mOld.get(oldPosition);
            Object after = mNew.get(newPosition);

            if (before instanceof VideoRows.Shelf) {
                return sameShelf((VideoRows.Shelf) before, (VideoRows.Shelf) after);
            }

            // A header is its text; a video is drawn again only when it is another object (its details may differ)
            return before instanceof String || before == after;
        }

        static boolean sameItem(Object before, Object after) {
            if (before instanceof VideoRows.Shelf || after instanceof VideoRows.Shelf) {
                return before instanceof VideoRows.Shelf && after instanceof VideoRows.Shelf
                        && java.util.Objects.equals(((VideoRows.Shelf) before).key, ((VideoRows.Shelf) after).key);
            }

            return before.getClass() == after.getClass() && before.equals(after);
        }

        /** The same title and the very same videos in the same order */
        static boolean sameShelf(VideoRows.Shelf before, VideoRows.Shelf after) {
            if (!java.util.Objects.equals(before.key, after.key) || !java.util.Objects.equals(before.title, after.title)
                    || before.videos.size() != after.videos.size()) {
                return false;
            }

            for (int i = 0; i < before.videos.size(); i++) {
                if (before.videos.get(i) != after.videos.get(i)) {
                    return false;
                }
            }

            return true;
        }
    }

    private static final class VideoHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView aiLabel;
        final TextView title;
        final TextView author;
        final ImageView more;

        VideoHolder(View itemView, ImageView image, TextView aiLabel, TextView title, TextView author, ImageView more) {
            super(itemView);
            this.image = image;
            this.aiLabel = aiLabel;
            this.title = title;
            this.author = author;
            this.more = more;
        }
    }

    /** A 16:9 picture whatever the column's width */
    private static final class AspectImageView extends ImageView {
        AspectImageView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(width * 9 / 16, MeasureSpec.EXACTLY));
        }
    }
}
