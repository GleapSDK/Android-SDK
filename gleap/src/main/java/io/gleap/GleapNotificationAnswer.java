package io.gleap;

import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Sends a tapped reply or workflow button of a chat message's notification to the Gleap API as
 * the contact's answer.
 */
final class GleapNotificationAnswer {
    static final String PATH = "/v3/shared/outbound-buttons/answer";
    // The card waits at most this long before it opens the conversation anyway.
    static final int TIMEOUT_MS = 8000;

    private static volatile Executor executor = GleapExecutor.SERIAL;

    private GleapNotificationAnswer() {
    }

    /**
     * Posts the answer on Gleap's request thread. {@code done} runs once on the main thread:
     * after the answer, a failure, or {@link #TIMEOUT_MS} without either.
     */
    static void send(final String shareToken, final String buttonId, final Runnable done) {
        final AtomicBoolean settled = new AtomicBoolean(false);
        final Runnable timeout = new Runnable() {
            @Override
            public void run() {
                if (settled.compareAndSet(false, true)) {
                    done.run();
                }
            }
        };
        GleapMainThread.postDelayed(timeout, TIMEOUT_MS);

        Runnable request = new Runnable() {
            @Override
            public void run() {
                try {
                    post(shareToken, buttonId);
                } catch (Exception e) {
                    GleapLog.w("Could not send the notification button's answer", e);
                } finally {
                    if (settled.compareAndSet(false, true)) {
                        GleapMainThread.removeCallbacks(timeout);
                        GleapMainThread.post(done);
                    }
                }
            }
        };
        try {
            executor.execute(request);
        } catch (Exception e) {
            // Rejected: the timeout still settles the tap.
            GleapLog.w("Could not queue the notification button's answer", e);
        }
    }

    private static void post(String shareToken, String buttonId) throws Exception {
        GleapSessionController controller = GleapSessionController.getInstance();
        GleapSession session = controller != null ? controller.getUserSession() : null;
        HttpURLConnection conn = GleapHttp.openSessionPost(PATH, session);
        try {
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            JSONObject body = new JSONObject();
            body.put("ticketShareToken", shareToken);
            body.put("buttonId", buttonId);
            GleapHttp.writeJson(conn, body);
            int status = conn.getResponseCode();
            if (!GleapHttp.isSuccess(status)) {
                GleapLog.w("The notification button's answer was refused: HTTP " + status);
            }
        } finally {
            conn.disconnect();
        }
    }

    // Tests only; null restores Gleap's request thread.
    static void setExecutorForTesting(Executor testExecutor) {
        executor = testExecutor != null ? testExecutor : GleapExecutor.SERIAL;
    }
}
