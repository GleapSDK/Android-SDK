package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.Callable;

/**
 * The chat button over the app's screen: screenshots for reports show the app without it, and a
 * screen reader finds it by name.
 */
@RunWith(AndroidJUnit4.class)
public class FeedbackButtonE2ETest extends E2ETestBase {
    private ActivityScenario<E2EHostActivity> host;

    @Before
    public void launchHost() {
        host = ActivityScenario.launch(E2EHostActivity.class);
        E2EEnvironment.awaitResumed(E2EHostActivity.class);
    }

    @After
    public void hideTheButtonAgain() throws Exception {
        showButton("HIDDEN", null);
        host.close();
    }

    @Test
    public void aReportScreenshotShowsTheAppWithoutTheChatButton() throws Exception {
        showButton("BUTTON_CLASSIC_BOTTOM", "Feedback");
        final View button = awaitButton(Button.class);
        final int[] center = new int[2];
        onMain(new Runnable() {
            @Override
            public void run() {
                button.getLocationInWindow(center);
                // The button's padding: its color, not its text.
                center[0] += 12;
                center[1] += button.getHeight() / 2;
            }
        });

        View screen = E2EEnvironment.resumedActivity().getWindow().getDecorView();
        E2EEnvironment.openWidget();

        Bitmap screenshot = GleapBug.getInstance().getScreenshot();
        assertNotNull("the widget opened with a screenshot", screenshot);
        int pixel = screenshot.getPixel(center[0] * screenshot.getWidth() / screen.getWidth(),
                center[1] * screenshot.getHeight() / screen.getHeight());
        assertEquals("the app's screen where the button is", hex(E2EHostActivity.BACKGROUND), hex(pixel));

        E2EEnvironment.closeWidget();
        E2EEnvironment.awaitResumed(E2EHostActivity.class);
        awaitButton(Button.class);
    }

    @Test
    public void aScreenReaderFindsTheRoundChatButtonByName() throws Exception {
        showButton("BOTTOM_RIGHT", " Help & feedback ");
        assertEquals("Help & feedback", String.valueOf(awaitView(ImageButton.class).getContentDescription()));

        showButton("BOTTOM_RIGHT", " ");
        assertEquals("Open support chat", String.valueOf(awaitView(ImageButton.class).getContentDescription()));
    }

    /** The fake server has no logo: it answers 404. */
    @Test
    public void theChatButtonShowsWhenItsLogoCannotBeLoaded() throws Exception {
        showButton("BOTTOM_RIGHT", "Feedback");
        awaitButton(ImageButton.class);
    }

    private static String hex(int color) {
        return String.format("#%08x", color);
    }

    /**
     * Applies the dashboard's button settings and draws the overlay again, as a new config does.
     */
    private static void showButton(final String position, final String text) throws Exception {
        final JSONObject config = new JSONObject(GleapConfig.getInstance().getPlainConfig().toString());
        final JSONObject flowConfig = config.getJSONObject("flowConfig")
                .put("feedbackButtonPosition", position)
                .put("buttonColor", "#ff0000")
                .put("widgetButtonText", text);
        final Activity activity = E2EEnvironment.resumedActivity();
        onMain(new Runnable() {
            @Override
            public void run() {
                GleapConfig gleapConfig = GleapConfig.getInstance();
                gleapConfig.hideFeedbackButton = false;
                gleapConfig.widgetPositionType = WidgetPositionType.NEW;
                gleapConfig.initConfig(config);
                GleapOverlayManager.getInstance().addLayoutToActivity(activity);
            }
        });
    }

    private static View awaitButton(final Class<? extends View> type) {
        final View button = awaitView(type);
        E2EEnvironment.waitUntil("the chat button is on screen", new E2EEnvironment.Condition() {
            @Override
            public boolean check() {
                return button.isShown() && button.getAlpha() == 1f && button.getWidth() > 0;
            }
        });
        return button;
    }

    private static View awaitView(final Class<? extends View> type) {
        return E2EEnvironment.waitFor("the chat button is added", E2EEnvironment.TIMEOUT_MS, new Callable<View>() {
            @Override
            public View call() {
                final View[] found = {null};
                onMain(new Runnable() {
                    @Override
                    public void run() {
                        ViewGroup container = GleapOverlayManager.getInstance().button.container;
                        for (int i = 0; container != null && i < container.getChildCount(); i++) {
                            if (type.isInstance(container.getChildAt(i))) {
                                found[0] = container.getChildAt(i);
                            }
                        }
                    }
                });
                return found[0];
            }
        });
    }

    private static void onMain(Runnable work) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(work);
    }
}
