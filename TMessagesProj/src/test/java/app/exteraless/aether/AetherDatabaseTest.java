package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.List;

/** What Room writes and reads can be seen only on a device, but not what goes into its rows. */
public class AetherDatabaseTest {

    private static AetherMessage throughTheRow(String json) {
        AetherMessage message = AetherMessage.parse(JsonParser.parseString(json).getAsJsonObject());
        AetherDatabase.MessageRow row = AetherDatabase.MessageRow.of(99, 12, message);
        assertEquals(99, row.userId);
        // The chat it was asked for, the same one its range is covered in
        assertEquals(12, row.peer);
        assertEquals(message.messageId, row.messageId);
        return row.toMessage();
    }

    @Test
    public void aRowKeepsEverything() {
        AetherMessage message = throughTheRow("{\"peer\":7,\"message_id\":4521,\"from\":8,\"out\":true,\"date\":1731600000,"
                + "\"edit_date\":1731600100,\"deleted_at\":1731603600,\"text\":\"some text\","
                + "\"entities\":[{\"type\":\"pre\",\"offset\":5,\"length\":4,\"language\":\"java\"}],\"reply_to_message_id\":4500,"
                + "\"forward\":{\"from_id\":77,\"from_name\":\"Ann\",\"date\":1731500000},\"media\":{\"type\":\"photo\"},"
                + "\"grouped_id\":\"g1\",\"has_history\":true}");
        assertEquals(12, message.peer);
        assertEquals(4521, message.messageId);
        assertEquals(8, message.from);
        assertTrue(message.out);
        assertEquals(1731600000, message.date);
        assertEquals(1731600100, message.editDate);
        assertEquals(1731603600, message.deletedAt);
        assertEquals("some text", message.text);
        assertEquals(1, message.entities.size());
        assertEquals("pre", message.entities.get(0).type);
        assertEquals("java", message.entities.get(0).language);
        assertEquals(4500, message.replyToMessageId);
        assertEquals(77, message.forward.fromId);
        assertEquals("Ann", message.forward.fromName);
        assertEquals(1731500000, message.forward.date);
        assertEquals("photo", message.mediaType);
        assertEquals("g1", message.groupedId);
        assertTrue(message.hasHistory);
    }

    @Test
    public void aRowKeepsWhatIsMissing() {
        AetherMessage message = throughTheRow("{\"peer\":7,\"message_id\":1}");
        assertEquals("", message.text);
        assertEquals(List.of(), message.entities);
        assertNull(message.forward);
        assertNull(message.mediaType);
        assertEquals("", message.groupedId);
        assertFalse(message.out);
        assertFalse(message.hasHistory);
    }

    /** Null would lose the line "forwarded" together with the unknown sender. */
    @Test
    public void aForwardFromNobodyIsStillAForward() {
        AetherMessage message = throughTheRow("{\"peer\":7,\"message_id\":1,\"forward\":{\"from_id\":0,\"from_name\":\"\",\"date\":0}}");
        assertEquals(0, message.forward.fromId);
        assertEquals("", message.forward.fromName);
    }
}
