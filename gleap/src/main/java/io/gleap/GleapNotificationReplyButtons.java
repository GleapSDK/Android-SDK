package io.gleap;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * What a chat message's notification card shows of the server's notification data: the text,
 * the sender's initials when there is no picture, and the reply buttons it may draw.
 */
final class GleapNotificationReplyButtons {
    static final float MESSAGE_LINE_HEIGHT_DP = 19.6f;
    private static final int MIN_MESSAGE_LINES = 2;
    private static final int MAX_MESSAGE_LINES = 15;

    // The server's button actions; a value it adds later is ignored.
    static final String ACTION_REPLY = "reply";
    static final String ACTION_WORKFLOW = "workflow";
    static final String ACTION_LINK = "link";
    static final String ACTION_CLOSE = "close";

    static final int MAX_BUTTONS = 3;

    /**
     * One button the card may draw.
     */
    static final class Button {
        final String id;
        final String label;
        final String action;
        // Only for links: an http(s) url.
        final String url;

        Button(String id, String label, String action, String url) {
            this.id = id;
            this.label = label;
            this.action = action;
            this.url = url;
        }

        // Reply and workflow buttons are sent to the server as the contact's answer.
        boolean isAnsweredByServer() {
            return ACTION_REPLY.equals(action) || ACTION_WORKFLOW.equals(action);
        }
    }

    private GleapNotificationReplyButtons() {
    }

    /**
     * The buttons of a notification's {@code data} that the card may draw, at most three, in
     * the server's order.
     */
    static List<Button> usableButtons(JSONObject data) {
        if (data == null || !(data.opt("buttons") instanceof JSONArray)) {
            return Collections.emptyList();
        }
        JSONArray stored = data.optJSONArray("buttons");
        boolean hasConversation = shareToken(data) != null;
        List<Button> usable = new ArrayList<>();
        for (int i = 0; i < stored.length() && usable.size() < MAX_BUTTONS; i++) {
            Button button = usableButton(stored.opt(i), hasConversation);
            if (button != null) {
                usable.add(button);
            }
        }
        return usable;
    }

    private static Button usableButton(Object entry, boolean hasConversation) {
        if (!(entry instanceof JSONObject)) {
            return null;
        }
        JSONObject json = (JSONObject) entry;
        String id = nonEmptyString(json.opt("id"));
        String label = nonEmptyString(json.opt("label"));
        String action = nonEmptyString(json.opt("action"));
        if (id == null || label == null || action == null) {
            return null;
        }
        if (ACTION_LINK.equals(action)) {
            String url = nonEmptyString(json.opt("url"));
            return isWebUrl(url) ? new Button(id, label, action, url) : null;
        }
        if (ACTION_CLOSE.equals(action)) {
            return new Button(id, label, action, null);
        }
        if (ACTION_REPLY.equals(action) || ACTION_WORKFLOW.equals(action)) {
            return hasConversation ? new Button(id, label, action, null) : null;
        }
        return null;
    }

    private static boolean isWebUrl(String url) {
        if (url == null) {
            return false;
        }
        String scheme = GleapExternalLinks.scheme(url);
        return "http".equals(scheme) || "https".equals(scheme);
    }

    /**
     * The conversation's share token of a notification's {@code data}, or null without one.
     */
    static String shareToken(JSONObject data) {
        JSONObject conversation = data != null ? data.optJSONObject("conversation") : null;
        return conversation != null ? nonEmptyString(conversation.opt("shareToken")) : null;
    }

    /**
     * The message the card shows: the whole message when the server sends it, else the
     * preview.
     */
    static String cardText(JSONObject data) {
        if (data == null) {
            return "";
        }
        String fullText = nonEmptyString(data.opt("fullText"));
        if (fullText != null) {
            return fullText;
        }
        Object text = data.opt("text");
        return text instanceof String ? (String) text : "";
    }

    /**
     * The sender's picture url, or "" without one. The server sends null for a teammate
     * without a picture.
     */
    static String senderPicture(JSONObject sender) {
        Object picture = sender != null ? sender.opt("profileImageUrl") : null;
        return picture instanceof String ? (String) picture : "";
    }

    /**
     * Up to two initials of a name: the first letter or digit of its first two words.
     */
    static String initials(String name) {
        if (name == null) {
            return "";
        }
        StringBuilder initials = new StringBuilder();
        for (String word : name.trim().split("\\s+")) {
            int offset = 0;
            while (offset < word.length()) {
                int codePoint = word.codePointAt(offset);
                if (Character.isLetterOrDigit(codePoint)) {
                    initials.appendCodePoint(codePoint);
                    break;
                }
                offset += Character.charCount(codePoint);
            }
            if (initials.codePointCount(0, initials.length()) == 2) {
                break;
            }
        }
        return initials.toString().toUpperCase(Locale.ROOT);
    }

    /**
     * The colour of a button's label: a dark primary colour, darkened, on a light theme (it
     * reads there and carries the brand), else the theme's own text colour.
     */
    static int labelColor(int primaryColor, boolean darkTheme, int themeTextColor) {
        int red = (primaryColor >> 16) & 0xFF;
        int green = (primaryColor >> 8) & 0xFF;
        int blue = primaryColor & 0xFF;
        double yiq = ((red * 299d) + (green * 587d) + (blue * 114d)) / 1000d;
        if (darkTheme || yiq >= 160d) {
            return themeTextColor;
        }
        return 0xFF000000 | (Math.max(0, red - 60) << 16) | (Math.max(0, green - 60) << 8) | Math.max(0, blue - 60);
    }

    private static String nonEmptyString(Object value) {
        return value instanceof String && ((String) value).length() > 0 ? (String) value : null;
    }

    /**
     * How many lines of a message a card shows when {@code freeHeightDp} are free for its text:
     * the whole 19.6dp lines that fit, at least 2 and at most 15.
     */
    static int messageLineLimit(float freeHeightDp) {
        int lines = (int) Math.floor(freeHeightDp / MESSAGE_LINE_HEIGHT_DP);
        return Math.max(MIN_MESSAGE_LINES, Math.min(MAX_MESSAGE_LINES, lines));
    }

    /**
     * The preview a news card shows under its title: {@code previewText} when the server sends
     * it as a string that is not blank, trimmed; "" otherwise, and the card shows the sender.
     */
    static String newsPreview(JSONObject data) {
        Object preview = data != null ? data.opt("previewText") : null;
        return preview instanceof String ? ((String) preview).trim() : "";
    }

    /**
     * Whether an answer sent as the session {@code sentAs} (its id, null without a session)
     * still belongs to the session {@code current}: false after a logout or when another
     * contact signed in.
     */
    static boolean sameContact(String sentAs, String current) {
        return sentAs == null ? current == null : sentAs.equals(current);
    }
}
