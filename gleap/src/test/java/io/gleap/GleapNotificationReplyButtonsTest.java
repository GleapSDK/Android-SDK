package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.List;

/**
 * What a chat message's notification card shows: its text, the sender's initials without a
 * picture, the reply buttons it may draw and the colour of their labels.
 */
public class GleapNotificationReplyButtonsTest {

    private static JSONObject button(String id, String label, String action) throws Exception {
        JSONObject button = new JSONObject();
        button.put("id", id);
        button.put("label", label);
        button.put("action", action);
        return button;
    }

    private static JSONObject link(String id, String label, String url) throws Exception {
        return button(id, label, "link").put("url", url);
    }

    private static JSONObject data(String shareToken, JSONArray buttons) throws Exception {
        JSONObject data = new JSONObject();
        data.put("text", "Hello");
        if (shareToken != null) {
            data.put("conversation", new JSONObject().put("shareToken", shareToken));
        }
        if (buttons != null) {
            data.put("buttons", buttons);
        }
        return data;
    }

    private static String ids(List<GleapNotificationReplyButtons.Button> buttons) {
        StringBuilder ids = new StringBuilder();
        for (GleapNotificationReplyButtons.Button button : buttons) {
            if (ids.length() > 0) {
                ids.append(",");
            }
            ids.append(button.id);
        }
        return ids.toString();
    }

    @Test
    public void keepsEveryKnownActionInTheServersOrder() throws Exception {
        JSONArray buttons = new JSONArray()
                .put(button("a", "Yes", "reply"))
                .put(button("b", "Start", "workflow"))
                .put(link("c", "Docs", "https://example.com/docs"));

        List<GleapNotificationReplyButtons.Button> usable =
                GleapNotificationReplyButtons.usableButtons(data("token-1", buttons));

        assertEquals("usableButtons should keep reply, workflow and link in order", "a,b,c", ids(usable));
        assertEquals("Yes", usable.get(0).label);
        assertEquals("reply", usable.get(0).action);
        assertEquals("https://example.com/docs", usable.get(2).url);
        assertTrue("a reply button is answered by the server", usable.get(0).isAnsweredByServer());
        assertTrue("a workflow button is answered by the server", usable.get(1).isAnsweredByServer());
        assertFalse("a link button is not answered by the server", usable.get(2).isAnsweredByServer());
    }

    @Test
    public void ignoresEntriesWithoutAUsableIdLabelOrAction() throws Exception {
        JSONArray buttons = new JSONArray()
                .put("not an object")
                .put(42)
                .put(JSONObject.NULL)
                .put(new JSONObject().put("label", "No id").put("action", "close"))
                .put(button("", "Empty id", "close"))
                .put(new JSONObject().put("id", 7).put("label", "Number id").put("action", "close"))
                .put(new JSONObject().put("id", "x").put("action", "close"))
                .put(button("y", "", "close"))
                .put(new JSONObject().put("id", "z").put("label", 3).put("action", "close"))
                .put(button("u", "Unknown", "snooze"))
                .put(new JSONObject().put("id", "n").put("label", "No action"))
                .put(button("ok", "Close", "close"));

        List<GleapNotificationReplyButtons.Button> usable =
                GleapNotificationReplyButtons.usableButtons(data("token-1", buttons));

        assertEquals("only the well-formed close button should be kept", "ok", ids(usable));
    }

    @Test
    public void aLinkNeedsAnHttpOrHttpsUrl() throws Exception {
        JSONArray buttons = new JSONArray()
                .put(button("none", "No url", "link"))
                .put(link("empty", "Empty url", ""))
                .put(link("js", "Script", "javascript:alert(1)"))
                .put(link("intent", "Intent", "intent://scan/#Intent;end"))
                .put(link("ftp", "Ftp", "ftp://example.com/file"))
                .put(link("http", "Http", "http://example.com"))
                .put(link("https", "Https", "HTTPS://example.com/path"));

        List<GleapNotificationReplyButtons.Button> usable =
                GleapNotificationReplyButtons.usableButtons(data("token-1", buttons));

        assertEquals("only http(s) links should be kept", "http,https", ids(usable));
    }

    @Test
    public void repliesAndWorkflowsNeedTheConversationsShareToken() throws Exception {
        JSONArray buttons = new JSONArray()
                .put(button("r", "Reply", "reply"))
                .put(button("w", "Workflow", "workflow"))
                .put(link("l", "Docs", "https://example.com"))
                .put(button("c", "Close", "close"));

        assertEquals("without a conversation only link and close should be kept",
                "l,c", ids(GleapNotificationReplyButtons.usableButtons(data(null, buttons))));
        assertEquals("with an empty share token only link and close should be kept",
                "l,c", ids(GleapNotificationReplyButtons.usableButtons(data("", buttons))));
    }

    @Test
    public void drawsAtMostThreeButtons() throws Exception {
        JSONArray buttons = new JSONArray()
                .put(button("bad", "Unknown", "snooze"))
                .put(button("1", "One", "reply"))
                .put(button("2", "Two", "reply"))
                .put(button("3", "Three", "close"))
                .put(button("4", "Four", "close"));

        assertEquals("the first three usable buttons should be kept", "1,2,3",
                ids(GleapNotificationReplyButtons.usableButtons(data("token-1", buttons))));
    }

    @Test
    public void noButtonsWhenTheServerSendsNone() throws Exception {
        assertTrue(GleapNotificationReplyButtons.usableButtons(data("token-1", null)).isEmpty());
        assertTrue(GleapNotificationReplyButtons.usableButtons(data("token-1", null).put("buttons", "reply")).isEmpty());
        assertTrue(GleapNotificationReplyButtons.usableButtons(data("token-1", new JSONArray())).isEmpty());
        assertTrue(GleapNotificationReplyButtons.usableButtons(null).isEmpty());
    }

    @Test
    public void theCardShowsTheFullTextWhenTheServerSendsIt() throws Exception {
        JSONObject data = new JSONObject().put("text", "Short preview…").put("fullText", "First paragraph\nSecond paragraph");

        assertEquals("First paragraph\nSecond paragraph", GleapNotificationReplyButtons.cardText(data));
    }

    @Test
    public void theCardFallsBackToThePreviewText() throws Exception {
        assertEquals("an older server sends no fullText", "Preview",
                GleapNotificationReplyButtons.cardText(new JSONObject().put("text", "Preview")));
        assertEquals("an empty fullText is not shown", "Preview",
                GleapNotificationReplyButtons.cardText(new JSONObject().put("text", "Preview").put("fullText", "")));
        assertEquals("a fullText that is not a string is not shown", "Preview",
                GleapNotificationReplyButtons.cardText(new JSONObject().put("text", "Preview").put("fullText", 12)));
        assertEquals("no text at all is an empty card text", "",
                GleapNotificationReplyButtons.cardText(new JSONObject()));
        assertEquals("", GleapNotificationReplyButtons.cardText(null));
    }

    @Test
    public void initialsAreTheFirstLettersOfTheFirstTwoWords() {
        assertEquals("LB", GleapNotificationReplyButtons.initials("Lukas Böhler"));
        assertEquals("JR", GleapNotificationReplyButtons.initials("  john   ronald reuel tolkien "));
        assertEquals("A", GleapNotificationReplyButtons.initials("anna"));
        assertEquals("É", GleapNotificationReplyButtons.initials("élise"));
        assertEquals("punctuation is skipped", "MO", GleapNotificationReplyButtons.initials("(Mary) O'Neil"));
        assertEquals("", GleapNotificationReplyButtons.initials(""));
        assertEquals("", GleapNotificationReplyButtons.initials("   "));
        assertEquals("", GleapNotificationReplyButtons.initials(null));
    }

    @Test
    public void aDarkPrimaryColourDarkenedLabelsTheButtonsOnALightTheme() {
        int primary = 0xFF485BFF;
        int themeText = 0xFF000000;

        assertEquals("a dark primary colour is darkened by 60 per channel",
                0xFF0C1FC3, GleapNotificationReplyButtons.labelColor(primary, false, themeText));
        assertEquals("channels stop at 0",
                0xFF000004, GleapNotificationReplyButtons.labelColor(0xFF203040, false, themeText));
    }

    @Test
    public void aLightPrimaryColourOrADarkThemeUsesTheThemesTextColour() {
        assertEquals("a light primary colour would not read on a light card",
                0xFF000000, GleapNotificationReplyButtons.labelColor(0xFFFFD000, false, 0xFF000000));
        assertEquals("a dark theme keeps its own text colour",
                0xFFFFFFFF, GleapNotificationReplyButtons.labelColor(0xFF485BFF, true, 0xFFFFFFFF));
    }

    @Test
    public void aSenderWithoutAPictureHasNoPictureUrl() throws Exception {
        assertEquals("", GleapNotificationReplyButtons.senderPicture(new JSONObject().put("name", "Anna")));
        // The server sends null for a teammate without a picture.
        assertEquals("", GleapNotificationReplyButtons.senderPicture(
                new JSONObject().put("name", "Anna").put("profileImageUrl", JSONObject.NULL)));
        assertEquals("", GleapNotificationReplyButtons.senderPicture(new JSONObject().put("profileImageUrl", 7)));
        assertEquals("", GleapNotificationReplyButtons.senderPicture(null));
    }

    @Test
    public void aSendersPictureUrlIsKept() throws Exception {
        assertEquals("https://img.test/anna.png", GleapNotificationReplyButtons.senderPicture(
                new JSONObject().put("profileImageUrl", "https://img.test/anna.png")));
    }

    @Test
    public void aLongMessageShowsTheWholeLinesThatFitTheFreeHeightBetweenTwoAndFifteen() {
        // One line is 19.6dp high.
        float[] heights = {1000f, 294f, 293f, 100f, 98f, 97f, 39.2f, 10f, 0f, -50f};
        int[] lines = {15, 15, 14, 5, 5, 4, 2, 2, 2, 2};
        for (int i = 0; i < heights.length; i++) {
            assertEquals("lines for a free height of " + heights[i] + "dp", lines[i],
                    GleapNotificationReplyButtons.messageLineLimit(heights[i]));
        }
    }

    @Test
    public void aNewsCardShowsThePreviewTextTheServerSendsAsAString() throws Exception {
        assertEquals("Add up to three buttons.",
                GleapNotificationReplyButtons.newsPreview(new JSONObject().put("previewText", "  Add up to three buttons.\n")));
    }

    @Test
    public void aNewsCardHasNoPreviewWithoutAUsableString() throws Exception {
        assertEquals("no data", "", GleapNotificationReplyButtons.newsPreview(null));
        assertEquals("no field", "", GleapNotificationReplyButtons.newsPreview(new JSONObject()));
        assertEquals("JSON null", "", GleapNotificationReplyButtons.newsPreview(new JSONObject().put("previewText", JSONObject.NULL)));
        assertEquals("blank", "", GleapNotificationReplyButtons.newsPreview(new JSONObject().put("previewText", "  \n ")));
        assertEquals("a number", "", GleapNotificationReplyButtons.newsPreview(new JSONObject().put("previewText", 7)));
        assertEquals("an object", "", GleapNotificationReplyButtons.newsPreview(
                new JSONObject().put("previewText", new JSONObject().put("localized", new JSONObject().put("en", "Hi")))));
    }

    @Test
    public void anAnswerThatReturnsAfterALogoutIsNotThisContactsAnyMore() {
        assertTrue("the same contact", GleapNotificationReplyButtons.sameContact("gid-1", "gid-1"));
        assertTrue("no session before and after", GleapNotificationReplyButtons.sameContact(null, null));
        assertFalse("logged out meanwhile", GleapNotificationReplyButtons.sameContact("gid-1", null));
        assertFalse("another contact signed in meanwhile", GleapNotificationReplyButtons.sameContact("gid-1", "gid-2"));
        assertFalse("a session started meanwhile", GleapNotificationReplyButtons.sameContact(null, "gid-2"));
    }
}
