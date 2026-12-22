package io.gleap;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GleapViewSizeWatcherTest {
    @Test
    public void aRotationOrAResizedWindowIsASizeChange() {
        assertTrue("portrait to landscape", GleapViewSizeWatcher.sizeChanged(2400, 1080, 1080, 2400));
        assertTrue("a narrower window", GleapViewSizeWatcher.sizeChanged(600, 2400, 1080, 2400));
        assertTrue("a lower window", GleapViewSizeWatcher.sizeChanged(1080, 1500, 1080, 2400));
    }

    @Test
    public void theFirstLayoutAndALayoutOfTheSameSizeAreNoChange() {
        assertFalse("first layout, from no size", GleapViewSizeWatcher.sizeChanged(1080, 2400, 0, 0));
        assertFalse("first layout, from no height", GleapViewSizeWatcher.sizeChanged(1080, 2400, 1080, 0));
        assertFalse("same size", GleapViewSizeWatcher.sizeChanged(1080, 2400, 1080, 2400));
    }
}
