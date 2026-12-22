package io.gleap;

import static io.gleap.GleapHelper.convertDpToPixel;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.List;

/**
 * The reply buttons under a chat message's notification card: pills in rows that wrap, aligned
 * to the launcher's side. A tap acts on the button only, never on the card.
 */
final class GleapNotificationButtonRow extends ViewGroup {
    private GleapChatMessage message;
    private final boolean alignStart;
    private final int horizontalGap;
    private final int verticalGap;
    private boolean busy;

    GleapNotificationButtonRow(Context context) {
        super(context);
        WidgetPosition position = GleapConfig.getInstance().getWidgetPosition();
        // The web widget's container--left: the stack sits at the start side.
        this.alignStart = position == WidgetPosition.BOTTOM_LEFT || position == WidgetPosition.CLASSIC_LEFT;
        this.horizontalGap = convertDpToPixel(4, context);
        this.verticalGap = convertDpToPixel(8, context);
        setClipChildren(false);
        setClipToPadding(false);
        // A tap between two buttons is not a tap on the card.
        setClickable(true);
    }

    /**
     * The row for the message's buttons, or null when it has none to draw.
     */
    static GleapNotificationButtonRow create(Activity activity, GleapChatMessage message) {
        List<GleapNotificationReplyButtons.Button> buttons = message.getReplyButtons();
        if (buttons.isEmpty()) {
            return null;
        }
        GleapNotificationButtonRow row = new GleapNotificationButtonRow(activity);
        row.message = message;
        for (GleapNotificationReplyButtons.Button button : buttons) {
            row.addView(row.pill(activity, button), new LayoutParams(LayoutParams.WRAP_CONTENT, convertDpToPixel(36, activity)));
        }
        return row;
    }

    private TextView pill(Activity activity, final GleapNotificationReplyButtons.Button button) {
        int primary = GleapNotificationStyle.primaryColor();
        int background = GleapNotificationStyle.backgroundColor();
        int label = GleapNotificationReplyButtons.labelColor(primary, GleapNotificationStyle.isDarkTheme(),
                GleapNotificationStyle.messageTextColor());

        TextView pill = new TextView(activity);
        pill.setText(button.label);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        pill.setSingleLine();
        pill.setEllipsize(TextUtils.TruncateAt.END);
        pill.setGravity(Gravity.CENTER);
        int padding = convertDpToPixel(14, activity);
        pill.setPadding(padding, 0, padding, 0);
        pill.setMaxWidth(GleapNotificationStyle.stackWidthPx(activity));
        pill.setTextColor(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_pressed}, new int[]{}},
                new int[]{GleapNotificationStyle.contrastOf(primary), label}));

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pillShape(activity, primary, primary));
        states.addState(new int[]{}, pillShape(activity, background, GleapNotificationStyle.buttonHairlineColor()));
        pill.setBackground(states);
        pill.setElevation(convertDpToPixel(2, activity));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pill.setOutlineSpotShadowColor(Color.argb(60, 0, 0, 0));
            pill.setOutlineAmbientShadowColor(Color.argb(40, 0, 0, 0));
        }

        pill.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    act(button);
                } catch (Exception e) {
                    GleapLog.w("Could not handle a notification button", e);
                }
            }
        });
        return pill;
    }

    private static GradientDrawable pillShape(Activity activity, int fill, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(convertDpToPixel(18, activity));
        shape.setColor(fill);
        shape.setStroke(convertDpToPixel(1, activity), stroke);
        return shape;
    }

    // The id of the session the SDK acts for, or null without one.
    private static String currentContactId() {
        GleapSessionController sessions = GleapSessionController.getInstance();
        GleapSession session = sessions != null ? sessions.getUserSession() : null;
        return session != null ? session.getId() : null;
    }

    private void act(GleapNotificationReplyButtons.Button button) {
        if (busy || message == null) {
            return;
        }
        if (GleapNotificationReplyButtons.ACTION_CLOSE.equals(button.action)) {
            message.removeCard();
            return;
        }
        if (GleapNotificationReplyButtons.ACTION_LINK.equals(button.action)) {
            if (GleapExternalLinks.mayOpen(button.url)) {
                GleapLinkHandler.handleLink(button.url);
            }
            message.removeCard();
            return;
        }
        busy = true;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).setEnabled(false);
            getChildAt(i).setAlpha(0.6f);
        }
        final String answeredAs = currentContactId();
        // The conversation opens after a failed answer too, so the contact can type it instead.
        GleapNotificationAnswer.send(message.getShareToken(), button.id, new Runnable() {
            @Override
            public void run() {
                // After a logout the conversation is not this contact's any more.
                if (!GleapNotificationReplyButtons.sameContact(answeredAs, currentContactId())) {
                    return;
                }
                message.removeCard();
                message.openConversation();
            }
        });
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int maxWidth = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE : MeasureSpec.getSize(widthMeasureSpec);
        int childWidthSpec = MeasureSpec.makeMeasureSpec(maxWidth == Integer.MAX_VALUE ? 0 : maxWidth,
                maxWidth == Integer.MAX_VALUE ? MeasureSpec.UNSPECIFIED : MeasureSpec.AT_MOST);
        int lineWidth = 0;
        int lineHeight = 0;
        int widest = 0;
        int height = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.measure(childWidthSpec, MeasureSpec.makeMeasureSpec(child.getLayoutParams().height, MeasureSpec.EXACTLY));
            int width = child.getMeasuredWidth();
            if (lineWidth > 0 && lineWidth + horizontalGap + width > maxWidth) {
                height += lineHeight + verticalGap;
                lineWidth = 0;
                lineHeight = 0;
            }
            lineWidth += (lineWidth > 0 ? horizontalGap : 0) + width;
            lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
            widest = Math.max(widest, lineWidth);
        }
        height += lineHeight;
        int width = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY ? maxWidth : widest;
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        // Start and end follow the layout direction, as the web widget's flex row.
        boolean alignPhysicalLeft = alignStart != rtl;
        int first = 0;
        int y = 0;
        while (first < getChildCount()) {
            int last = first;
            int lineWidth = getChildAt(first).getMeasuredWidth();
            int lineHeight = getChildAt(first).getMeasuredHeight();
            while (last + 1 < getChildCount()
                    && lineWidth + horizontalGap + getChildAt(last + 1).getMeasuredWidth() <= width) {
                last++;
                lineWidth += horizontalGap + getChildAt(last).getMeasuredWidth();
                lineHeight = Math.max(lineHeight, getChildAt(last).getMeasuredHeight());
            }
            int lineLeft = alignPhysicalLeft ? 0 : width - lineWidth;
            int x = rtl ? lineLeft + lineWidth : lineLeft;
            for (int i = first; i <= last; i++) {
                View child = getChildAt(i);
                int childWidth = child.getMeasuredWidth();
                int childLeft = rtl ? x - childWidth : x;
                child.layout(childLeft, y, childLeft + childWidth, y + child.getMeasuredHeight());
                x = rtl ? childLeft - horizontalGap : childLeft + childWidth + horizontalGap;
            }
            y += lineHeight + verticalGap;
            first = last + 1;
        }
    }
}
