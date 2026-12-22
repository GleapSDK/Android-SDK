package io.gleap;

import android.app.Activity;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The message cards over the app's screen.
 */
@RunWith(AndroidJUnit4.class)
public class NotificationCardsE2ETest extends E2ETestBase {
    private static final int OFFSET_DP = 100;

    private ActivityScenario<E2EHostActivity> host;

    @Before
    public void launchHost() {
        host = ActivityScenario.launch(E2EHostActivity.class);
        E2EEnvironment.awaitResumed(E2EHostActivity.class);
    }

    @After
    public void removeTheCards() {
        Gleap.getInstance().setNotificationContainerOffset(0, 0);
        onMain(new Runnable() {
            @Override
            public void run() {
                GleapOverlayManager.getInstance().clearMessages();
            }
        });
        host.close();
    }

    @Test
    public void anOffsetSetWhileTheScreenIsOpenMovesTheCards() {
        final View card = showCard();
        final int before = bottomOf(card);
        float density = card.getResources().getDisplayMetrics().density;
        final int offset = Math.round(OFFSET_DP * density);

        Gleap.getInstance().setNotificationContainerOffset(0, OFFSET_DP);

        E2EEnvironment.waitUntil("the card moved up by the offset", new E2EEnvironment.Condition() {
            @Override
            public boolean check() {
                return Math.abs(before - bottomOf(card) - offset) <= 2;
            }
        });
    }

    private static View showCard() {
        final Activity activity = E2EEnvironment.resumedActivity();
        final View[] card = {null};
        onMain(new Runnable() {
            @Override
            public void run() {
                GleapOverlayManager overlay = GleapOverlayManager.getInstance();
                overlay.addLayoutToActivity(activity);
                GleapChatMessage message = new GleapChatMessage("outbound-1", "notification", "Hello", "share-1",
                        new GleapSender("Lena", "", false), null, null, 0, 0, null, null, null, null);
                overlay.addNotification(message, activity);
                card[0] = message.getComponent(activity);
            }
        });
        E2EEnvironment.waitUntil("the card is on screen", new E2EEnvironment.Condition() {
            @Override
            public boolean check() {
                return card[0].isShown() && card[0].getAlpha() == 1f && card[0].getTranslationY() == 0f;
            }
        });
        return card[0];
    }

    private static int bottomOf(final View view) {
        final int[] bottom = {0};
        onMain(new Runnable() {
            @Override
            public void run() {
                int[] location = new int[2];
                view.getLocationInWindow(location);
                bottom[0] = location[1] + view.getHeight();
            }
        });
        return bottom[0];
    }

    private static void onMain(Runnable work) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(work);
    }
}
