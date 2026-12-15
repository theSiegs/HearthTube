package com.thesiegs.hearthtube.mobile.ui;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Glide refuses (it throws) a load for an activity that is already destroyed. The presenters still hold a screen
 * that closed a moment ago, for instance while the next video opens a new player, so a picture they hand over then
 * is dropped instead.
 */
public final class Images {
    private Images() {
    }

    /** A picture may be loaded into this view: its activity, if it has one, isn't destroyed or finishing */
    public static boolean canLoad(@Nullable View view) {
        return view != null && canLoad(view.getContext());
    }

    public static boolean canLoad(@Nullable Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                Activity activity = (Activity) context;
                return !activity.isDestroyed() && !activity.isFinishing();
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return context != null;
    }
}
