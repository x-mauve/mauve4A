package app.exteraless.keyring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

public class KeyringStringsTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[sd]");

    @Test
    public void bothLanguagesHaveTheSameKeys() throws Exception {
        assertEquals(read("values").keySet(), read("values-ru-rRU").keySet());
    }

    @Test
    public void everyPairTakesTheSameArguments() throws Exception {
        Map<String, String> russian = read("values-ru-rRU");
        for (Map.Entry<String, String> english : read("values").entrySet()) {
            assertNotNull(english.getKey(), russian.get(english.getKey()));
            assertEquals(english.getKey(), placeholders(english.getValue()), placeholders(russian.get(english.getKey())));
        }
    }

    @Test
    public void pluralsHaveAllForms() throws Exception {
        for (String values : new String[]{"values", "values-ru-rRU"}) {
            Map<String, String> strings = read(values);
            for (String key : new String[]{"OEKeyringPhrases", "OEKeyringCloses"}) {
                for (String form : new String[]{"_one", "_two", "_few", "_many", "_other"}) {
                    assertNotNull(values + " " + key + form, strings.get(key + form));
                }
            }
        }
    }

    private static Map<String, String> read(String values) throws Exception {
        File file = new File("src/main/res/" + values + "/strings_oe_keyring.xml");
        NodeList nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                .getElementsByTagName("string");
        Map<String, String> strings = new LinkedHashMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element element = (Element) nodes.item(i);
            assertEquals("twice: " + element.getAttribute("name"), null,
                    strings.put(element.getAttribute("name"), element.getTextContent()));
        }
        return strings;
    }

    private static List<String> placeholders(String text) {
        List<String> found = new ArrayList<>();
        for (Matcher matcher = PLACEHOLDER.matcher(text); matcher.find(); ) {
            found.add(matcher.group());
        }
        Collections.sort(found);
        return found;
    }
}
