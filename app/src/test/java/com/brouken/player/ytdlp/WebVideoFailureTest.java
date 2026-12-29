package com.brouken.player.ytdlp;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WebVideoFailureTest {
    @Test
    public void regionalRejectionIsDifferentFromATemporaryNetworkFailure() {
        assertEquals(WebVideo.Failure.REGION, WebVideo.failure(new YtDlp.Result(1, "",
                "ERROR: [youtube] Test clip: This video is not available in your country")).kind);
        assertEquals(WebVideo.Failure.NETWORK, WebVideo.failure(new YtDlp.Result(1, "",
                "ERROR: [youtube] Test clip: Unable to download webpage: The read operation timed out")).kind);
        assertEquals(WebVideo.Failure.UNSUPPORTED, WebVideo.failure(new YtDlp.Result(1, "",
                "ERROR: Test clip: Unable to download webpage: HTTP Error 410: Gone")).kind);
    }

    @Test
    public void challengePauseOnlyAppliesToTheSamePageAndAllowsExplicitRetry() {
        final WebVideo.Failure failure = new WebVideo.Failure(WebVideo.Failure.LOGIN, "Confirm you are not a bot");
        final WebVideo.BotPause pause = new WebVideo.BotPause("first", failure, 1_000);
        assertTrue(pause.applies("first", false, 2_000));
        assertFalse(pause.applies("second", false, 2_000));
        assertFalse(pause.applies("first", true, 2_000));
        assertFalse(pause.applies("first", false, 301_000));
    }
}
