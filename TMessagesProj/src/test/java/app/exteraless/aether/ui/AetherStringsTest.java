package app.exteraless.aether.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AetherStringsTest {

    private static final Pattern NAME = Pattern.compile("<string name=\"(\\w+)\">");

    /** The build drops a string without an English one, and Russian numbers would get a wrong form then. */
    @Test
    public void bothLanguagesHaveTheSameStrings() throws IOException {
        assertEquals(names("values"), names("values-ru-rRU"));
    }

    private static Set<String> names(String folder) throws IOException {
        byte[] file = Files.readAllBytes(Paths.get("src/main/res", folder, "strings_oe_aether.xml"));
        Set<String> names = new TreeSet<>();
        Matcher matcher = NAME.matcher(new String(file, StandardCharsets.UTF_8));
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }
}
