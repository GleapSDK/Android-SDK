package io.gleap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * A tap on a reply or workflow button under a chat message's notification: the answer is posted
 * with the session's headers, and the card is told exactly once, on the main thread, whether the
 * request succeeded, failed or never came back.
 */
public class GleapNotificationAnswerTest {
    private static final String PATH = "/v3/shared/outbound-buttons/answer";

    private SdkTestEnvironment sdk;
    private final List<Runnable> heldRequests = new ArrayList<>();
    private int doneCount;
    private final Runnable done = new Runnable() {
        @Override
        public void run() {
            doneCount++;
        }
    };

    @Before
    public void setUp() {
        sdk = new SdkTestEnvironment();
        sdk.storeSession("id-1", "hash-1");
        sdk.controller.setSessionLoaded(true);
        runRequestsRightAway();
    }

    @After
    public void tearDown() {
        GleapNotificationAnswer.setExecutorForTesting(null);
        sdk.tearDown();
    }

    private void runRequestsRightAway() {
        GleapNotificationAnswer.setExecutorForTesting(new Executor() {
            @Override
            public void execute(Runnable command) {
                command.run();
            }
        });
    }

    private void holdRequests() {
        GleapNotificationAnswer.setExecutorForTesting(new Executor() {
            @Override
            public void execute(Runnable command) {
                heldRequests.add(command);
            }
        });
    }

    @Test
    public void postsTheShareTokenAndButtonIdWithTheSessionHeaders() throws Exception {
        sdk.server.respond(PATH, 200, "{}");

        GleapNotificationAnswer.send("token-1", "button-1", done);

        FakeGleapServer.Request request = sdk.server.last(PATH);
        assertNotNull("send should POST " + PATH, request);
        assertEquals("POST", request.getRequestMethod());
        assertTrue("the answer goes to the configured API host",
                request.getURL().toString().startsWith(GleapConfig.getInstance().getApiUrl()));
        JSONObject body = request.bodyJson();
        assertEquals("token-1", body.getString("ticketShareToken"));
        assertEquals("button-1", body.getString("buttonId"));
        assertEquals("the body carries nothing else", 2, body.length());
        assertEquals(SdkTestEnvironment.SDK_KEY, request.getRequestProperty("Api-Token"));
        assertEquals("id-1", request.getRequestProperty("Gleap-Id"));
        assertEquals("hash-1", request.getRequestProperty("Gleap-Hash"));
    }

    @Test
    public void theRequestGivesUpAfterEightSeconds() {
        sdk.server.respond(PATH, 200, "{}");

        GleapNotificationAnswer.send("token-1", "button-1", done);

        FakeGleapServer.Request request = sdk.server.last(PATH);
        assertEquals("connect timeout", 8000, request.getConnectTimeout());
        assertEquals("read timeout", 8000, request.getReadTimeout());
    }

    @Test
    public void doneRunsOnceOnTheMainThreadAfterASuccess() {
        sdk.server.respond(PATH, 200, "{}");

        GleapNotificationAnswer.send("token-1", "button-1", done);
        assertEquals("done must wait for the main thread", 0, doneCount);

        sdk.runMainThreadTasks();
        assertEquals("done should run once after the answer", 1, doneCount);
    }

    @Test
    public void doneRunsOnceAfterAnErrorStatus() {
        sdk.server.respond(PATH, 500, "{\"error\":\"boom\"}");

        GleapNotificationAnswer.send("token-1", "button-1", done);
        sdk.runMainThreadTasks();

        assertEquals("done should run once after a failed answer", 1, doneCount);
    }

    @Test
    public void doneRunsOnceWhenTheRequestCannotBeSent() {
        sdk.server.fail(PATH, new IOException("offline"));

        GleapNotificationAnswer.send("token-1", "button-1", done);
        sdk.runMainThreadTasks();

        assertEquals("done should run once when the device is offline", 1, doneCount);
    }

    @Test
    public void doneRunsOnceWhenTheAnswerNeverComesAndNotAgainWhenItArrivesLate() {
        holdRequests();
        sdk.server.respond(PATH, 200, "{}");

        GleapNotificationAnswer.send("token-1", "button-1", done);
        // The timeout is posted to the main thread; the request is still held back.
        sdk.runMainThreadTasks();
        assertEquals("the timeout should settle the tap", 1, doneCount);

        for (Runnable request : heldRequests) {
            request.run();
        }
        sdk.runMainThreadTasks();
        assertEquals("a late answer must not settle the tap a second time", 1, doneCount);
        assertEquals("the late request was still sent", 1, sdk.server.requestsTo(PATH).size());
    }
}
