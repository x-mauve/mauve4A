package app.exteraless.media;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

public class MediaViewerMenuTest {

    @Test
    public void actionsNotPickedGoToOther() {
        assertArrayEquals(new boolean[]{false, true, true},
                MediaViewerMenu.overflow(new boolean[]{true, true, true}, new boolean[]{true, false, false}));
    }

    @Test
    public void singleActionStaysInMainList() {
        assertArrayEquals(new boolean[]{false, false},
                MediaViewerMenu.overflow(new boolean[]{true, true}, new boolean[]{true, false}));
    }

    @Test
    public void hiddenActionsDoNotCount() {
        // the hidden one waits in Other, the only visible one does not join it
        assertArrayEquals(new boolean[]{false, true},
                MediaViewerMenu.overflow(new boolean[]{true, false}, new boolean[]{false, false}));
    }
}
