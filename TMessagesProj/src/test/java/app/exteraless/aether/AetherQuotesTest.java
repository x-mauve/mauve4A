package app.exteraless.aether;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class AetherQuotesTest {

    private static final long ME = 1;
    private static final long NINA = 7;

    private static AetherMessage message(int id, long from, String mediaType, String text) {
        AetherMessage message = new AetherMessage();
        message.peer = NINA;
        message.messageId = id;
        message.from = from;
        message.mediaType = mediaType;
        message.text = text;
        return message;
    }

    /** Newest first, as the cache gives them. */
    private final List<AetherMessage> messages = Arrays.asList(
            message(50, ME, null, "I'll take it, deal"),
            message(40, NINA, "photo", "Here is the gift"),
            message(30, NINA, null, "40 TON and it's yours, deal?"),
            message(20, NINA, "voice", ""));

    private int find(long author, String quote) {
        return AetherChats.originalOf(messages, author, quote, type -> "photo".equals(type) ? "Photo" : "Voice message");
    }

    @Test
    public void findsTheMessageThatHasTheQuote() {
        assertEquals(30, find(NINA, "40 TON and it's yours, deal?"));
        assertEquals(30, find(NINA, "it's yours"));
    }

    @Test
    public void anotherAuthorDoesNotCount() {
        assertEquals(30, find(NINA, "deal"));
        assertEquals(50, find(ME, "deal"));
        assertEquals(0, find(ME, "Here is the gift"));
    }

    @Test
    public void theNewestWinsWhenTheAuthorIsUnknown() {
        assertEquals(50, find(0, "deal"));
    }

    @Test
    public void anAttachmentIsFoundByItsLine() {
        assertEquals(20, find(NINA, "Voice message"));
        assertEquals(40, find(NINA, "Photo"));
        assertEquals(40, find(NINA, "Photo\nHere is the gift"));
    }

    @Test
    public void nothingIsFoundForAnEmptyQuote() {
        assertEquals(0, find(NINA, ""));
        assertEquals(0, find(NINA, "something else"));
    }
}
