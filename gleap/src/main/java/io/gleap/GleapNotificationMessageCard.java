package io.gleap;

import static io.gleap.GleapHelper.convertDpToPixel;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.cardview.widget.CardView;
import androidx.core.widget.TextViewCompat;

/**
 * The notification card of a chat message: the sender's picture (or initials), the whole
 * message and a "Sender • 5 minutes ago" line in one box, and the reply buttons under the box.
 * The box and its buttons form one view, so the stack measures and moves them together.
 */
final class GleapNotificationMessageCard {
    private static final int AVATAR_SIZE_DP = 32;
    private static final int AVATAR_GAP_DP = 10;
    private static final int PADDING_VERTICAL_DP = 12;
    private static final int PADDING_HORIZONTAL_DP = 14;
    private static final int MAX_TEXT_HEIGHT_DP = 300;

    private GleapNotificationMessageCard() {
    }

    /**
     * The card with its buttons, for the notification stack.
     */
    static LinearLayout build(Activity local, GleapChatMessage message) {
        View.OnClickListener onCardTap = message.cardClickListener();

        LinearLayout cardContent = new LinearLayout(local);
        cardContent.setOrientation(LinearLayout.HORIZONTAL);
        cardContent.setBaselineAligned(false);
        int vertical = convertDpToPixel(PADDING_VERTICAL_DP, local);
        int horizontal = convertDpToPixel(PADDING_HORIZONTAL_DP, local);
        cardContent.setPaddingRelative(horizontal, vertical, horizontal, vertical);

        View avatar = avatar(local, message);
        if (avatar != null) {
            int size = convertDpToPixel(AVATAR_SIZE_DP, local);
            LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(size, size);
            avatarParams.setMarginEnd(convertDpToPixel(AVATAR_GAP_DP, local));
            avatarParams.topMargin = convertDpToPixel(5, local);
            cardContent.addView(avatar, avatarParams);
        }

        LinearLayout body = new LinearLayout(local);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(messageText(local, message, onCardTap),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        int bodyWidth = GleapNotificationStyle.stackWidthPx(local) - (horizontal * 2)
                - (avatar != null ? convertDpToPixel(AVATAR_SIZE_DP + AVATAR_GAP_DP, local) : 0);
        View meta = metaRow(local, message, bodyWidth);
        if (meta != null) {
            LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            metaParams.topMargin = convertDpToPixel(3, local);
            body.addView(meta, metaParams);
        }
        cardContent.addView(body, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        CardView cardView = message.styledCard(local, cardContent);
        cardView.setOnClickListener(onCardTap);

        LinearLayout unit = new LinearLayout(local);
        unit.setId(View.generateViewId());
        unit.setOrientation(LinearLayout.VERTICAL);
        // The buttons' shadows draw outside the row.
        unit.setClipChildren(false);
        unit.setClipToPadding(false);
        unit.addView(cardView, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        unit.setOnClickListener(onCardTap);

        GleapNotificationButtonRow row = GleapNotificationButtonRow.create(local, message);
        if (row != null) {
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = convertDpToPixel(8, local);
            unit.addView(row, rowParams);
        }
        return unit;
    }

    /**
     * The height of a stacked card's box, without the button row under it. Every card of the
     * stack has its box as first child; {@code unitHeight} is the answer for anything else.
     */
    static int boxHeight(View unit, int unitHeight) {
        if (!(unit instanceof ViewGroup) || ((ViewGroup) unit).getChildCount() == 0) {
            return unitHeight;
        }
        View box = ((ViewGroup) unit).getChildAt(0);
        int height = box.getHeight() > 0 ? box.getHeight() : box.getMeasuredHeight();
        return height > 0 ? Math.min(height, unitHeight) : unitHeight;
    }

    // The sender's picture, their initials without one, or nothing without a name either.
    private static View avatar(Activity local, GleapChatMessage message) {
        GleapSender sender = message.getSender();
        if (sender == null) {
            return null;
        }
        String picture = sender.getProfileImageUrl();
        if (picture != null && !picture.equals("")) {
            return message.avatarImageView(local, AVATAR_SIZE_DP);
        }
        String initials = GleapNotificationReplyButtons.initials(sender.getName());
        if (initials.isEmpty()) {
            return null;
        }
        TextView initialsView = new TextView(local);
        initialsView.setText(initials);
        initialsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        initialsView.setTextColor(GleapNotificationStyle.messageTextColor());
        initialsView.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        initialsView.setGravity(Gravity.CENTER);
        initialsView.setSingleLine();
        initialsView.setIncludeFontPadding(false);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(GleapNotificationStyle.shadeOfColor(GleapNotificationStyle.backgroundColor(),
                GleapNotificationStyle.isDarkTheme() ? 30 : -12));
        initialsView.setBackground(circle);
        return initialsView;
    }

    // The whole message with its line breaks; past 300dp it scrolls inside the card.
    private static View messageText(Activity local, GleapChatMessage message, View.OnClickListener onCardTap) {
        TextView text = new TextView(local);
        text.setId(View.generateViewId());
        text.setText(message.getCardText().replace("{{name}}", message.getFirstName()));
        text.setTextColor(GleapNotificationStyle.messageTextColor());
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        int lineHeight = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 19.6f,
                local.getResources().getDisplayMetrics()));
        TextViewCompat.setLineHeight(text, lineHeight);
        // A tap on the text is a tap on the card; a drag scrolls a long message.
        text.setOnClickListener(onCardTap);

        ScrollView scroll = new CappedScrollView(local, convertDpToPixel(MAX_TEXT_HEIGHT_DP, local));
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(text, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    // "Sender • 5 minutes ago". Either half may be missing; the sender may truncate, the time never does.
    private static View metaRow(Activity local, GleapChatMessage message, int bodyWidth) {
        int metaColor = GleapNotificationStyle.metaTextColor();
        String senderName = message.getSender() != null ? message.getSender().getName() : null;
        boolean hasSenderName = senderName != null && !senderName.equals("");
        String timeLabel = GleapNotificationStyle.relativeTimeLabel(message.getSendAt(), message.getCreatedAt());
        if (!hasSenderName && timeLabel == null) {
            return null;
        }

        LinearLayout metaRow = new LinearLayout(local);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView timeTextView = timeLabel != null ? metaText(local, timeLabel, metaColor) : null;
        if (hasSenderName) {
            TextView senderTextView = metaText(local, senderName, metaColor);
            senderTextView.setEllipsize(TextUtils.TruncateAt.END);
            if (timeTextView != null) {
                float timeWidth = timeTextView.getPaint().measureText(timeLabel);
                int dotSpace = convertDpToPixel(13, local);
                senderTextView.setMaxWidth(Math.max(0, bodyWidth - dotSpace - (int) Math.ceil(timeWidth)));
            }
            metaRow.addView(senderTextView);

            if (timeTextView != null) {
                TextView dot = metaText(local, "•", Color.argb(153, Color.red(metaColor), Color.green(metaColor), Color.blue(metaColor)));
                LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                dotParams.setMarginStart(convertDpToPixel(5, local));
                dotParams.setMarginEnd(convertDpToPixel(5, local));
                metaRow.addView(dot, dotParams);
            }
        }
        if (timeTextView != null) {
            metaRow.addView(timeTextView);
        }
        return metaRow;
    }

    private static TextView metaText(Context context, String value, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setTextColor(color);
        view.setSingleLine();
        return view;
    }

    /**
     * A ScrollView that grows with its content up to a maximum height.
     */
    private static final class CappedScrollView extends ScrollView {
        private final int maxHeight;

        CappedScrollView(Context context, int maxHeight) {
            super(context);
            this.maxHeight = maxHeight;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            int size = MeasureSpec.getSize(heightMeasureSpec);
            int capped = mode == MeasureSpec.UNSPECIFIED ? maxHeight : Math.min(size, maxHeight);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST));
        }
    }
}
