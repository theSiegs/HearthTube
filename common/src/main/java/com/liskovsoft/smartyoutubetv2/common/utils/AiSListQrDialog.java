package com.liskovsoft.smartyoutubetv2.common.utils;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;

import java.util.EnumMap;
import java.util.Map;

/**
 * HearthTube: a QR code for AiSList's GitHub report form, filled in ({@link AiSListReport#issueUrl}), with a line on
 * what to do and the form's address as text. Made in memory only. Back (or a tap) closes it.
 */
public final class AiSListQrDialog {
    private static final int QR_PX = 600;
    private static final String SHORT_URL = "github.com/Override92/AiSList/issues";

    private AiSListQrDialog() {
    }

    public static void show(Context context, String title, String url) {
        Bitmap qr = create(url);

        if (!(context instanceof Activity) || qr == null) {
            MessageHelpers.showLongMessage(context, url);
            return;
        }

        Activity activity = (Activity) context;
        if (activity.isFinishing()) {
            return;
        }

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackgroundColor(Color.WHITE);
        int pad = dp(activity, 24);
        box.setPadding(pad, pad, pad, pad);

        box.addView(text(activity, title, 22, true));

        ImageView image = new ImageView(activity);
        image.setImageBitmap(qr);
        int side = Math.min(dp(activity, 260), Math.min(activity.getResources().getDisplayMetrics().widthPixels,
                activity.getResources().getDisplayMetrics().heightPixels) / 2);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(side, side);
        params.topMargin = dp(activity, 12);
        params.bottomMargin = dp(activity, 12);
        box.addView(image, params);

        TextView hint = text(activity, activity.getString(R.string.report_qr_hint), 16, false);
        box.addView(hint, new LinearLayout.LayoutParams(dp(activity, 460), LinearLayout.LayoutParams.WRAP_CONTENT));
        box.addView(text(activity, SHORT_URL, 14, false));

        box.setOnClickListener(view -> dialog.dismiss());
        dialog.setContentView(box);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        dialog.show();
    }

    /** The QR as a bitmap, or null when the text can't be one (too long) */
    static Bitmap create(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }

        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        // No character-set hint: the link is plain ASCII, and the hint adds an ECI header some phone scanners misread
        hints.put(EncodeHintType.MARGIN, 4);

        try {
            BitMatrix matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, QR_PX, QR_PX, hints);
            int width = matrix.getWidth();
            int height = matrix.getHeight();
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    pixels[y * width + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        } catch (WriterException | IllegalArgumentException e) {
            return null;
        }
    }

    private static TextView text(Context context, String value, int sp, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(Color.BLACK);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setGravity(Gravity.CENTER);
        if (bold) {
            view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        }
        return view;
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }
}
