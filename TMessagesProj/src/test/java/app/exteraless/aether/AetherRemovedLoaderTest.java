package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;
import org.telegram.messenger.Utilities;

import java.util.ArrayList;
import java.util.List;

public class AetherRemovedLoaderTest {

    private final FakeCache cache = new FakeCache();
    private final AetherRemoved removed = new AetherRemoved(new FakeRemovedStore(), () -> 5000L, Runnable::run);
    private final List<Utilities.Callback<AetherRemovedList>> requests = new ArrayList<>();
    private boolean folderOpen;
    private int shown;
    private final AetherRemovedLoader loader = new AetherRemovedLoader(requests::add, () -> folderOpen, () -> shown++);

    private AetherRemovedList list() {
        return AetherRemovedList.of(cache, removed, 1, peer -> false);
    }

    private void answer(int request, AetherRemovedList list) {
        requests.get(request).run(list);
    }

    @Test
    public void onlyTheLastAnswerCounts() {
        loader.load();
        loader.load();
        answer(0, list());
        assertNull(loader.list());
        AetherRemovedList last = list();
        answer(1, last);
        assertSame(last, loader.list());
        assertEquals(1, shown);
    }

    @Test
    public void saysNothingAfterTheScreenIsClosed() {
        loader.load();
        loader.cancel();
        answer(0, list());
        assertNull(loader.list());
        assertEquals(0, shown);
    }

    /** The old list may name chats of the folder. */
    @Test
    public void aClosedPrivateFolderLeavesTheScreenAtOnce() {
        folderOpen = true;
        loader.load();
        answer(0, list());
        loader.onChatsChanged();
        assertEquals(1, requests.size());
        folderOpen = false;
        loader.onChatsChanged();
        assertNull(loader.list());
        assertEquals(2, shown);
        assertEquals(2, requests.size());
    }

    /** The news of the folder may wait for an animation to end. */
    @Test
    public void anAnswerFromAnOpenFolderIsAskedForAgain() {
        folderOpen = true;
        loader.load();
        folderOpen = false;
        answer(0, list());
        assertNull(loader.list());
        assertEquals(2, requests.size());
    }

    @Test
    public void whatCouldNotBeCountedDoesNotReplaceTheNumbers() {
        loader.load();
        AetherRemovedList good = list();
        answer(0, good);
        cache.failReads = true;
        loader.load();
        answer(1, list());
        assertSame(good, loader.list());
    }
}
