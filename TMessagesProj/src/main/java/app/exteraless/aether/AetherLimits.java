package app.exteraless.aether;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** The limits of the plan the way the app shows them. The app knows their names, and the numbers come from the server. */
public final class AetherLimits {

    public static final String MESSAGES = "messages:stored";
    public static final String CHATS = "chats:tracked";
    public static final String VAULT_ENTRIES = "vault:entries";
    public static final String ACTIONS = "actions:saved";
    public static final String SEARCHES = "search:daily";
    public static final String EXPORTS = "export:weekly";
    public static final String PORTRAITS = "portrait:weekly";
    public static final String SEARCH_FILTERS = "search:filters";
    public static final String EXPORT_MESSAGES = "export:messages";
    public static final String HISTORY_VERSIONS = "history:versions";
    public static final String APPLICATIONS = "plugin:apps";

    /** When a limit starts over. */
    public enum Section {
        ARCHIVE(MESSAGES, CHATS, VAULT_ENTRIES, ACTIONS),
        DAY(SEARCHES),
        WEEK(EXPORTS, PORTRAITS),
        AT_ONCE(SEARCH_FILTERS, EXPORT_MESSAGES, HISTORY_VERSIONS, APPLICATIONS);

        private final String[] keys;

        Section(String... keys) {
            this.keys = keys;
        }
    }

    public static final class Row {
        public final String key;
        public final long limit;
        /** Null when the server doesn't count it. */
        public final Long used;

        private final Section section;

        private Row(Section section, AetherOverview.Limit limit) {
            this.section = section;
            this.key = limit.key;
            this.limit = limit.limit;
            this.used = limit.used;
        }

        public boolean isUnlimited() {
            return limit < 0;
        }

        /** Whether anything adds up to it. What is allowed at once never does. */
        public boolean isCounted() {
            return used != null && section != Section.AT_ONCE;
        }

        /** How full it is, from 0 to 1. */
        public float part() {
            if (used == null || used <= 0 || isUnlimited()) {
                return 0;
            }
            // A smaller plan may allow none of what a bigger one left behind
            return limit == 0 ? 1 : (float) Math.min(1, (double) used / limit);
        }
    }

    private AetherLimits() {
    }

    /** Without the sections that would be empty. */
    public static LinkedHashMap<Section, List<Row>> sections(AetherOverview overview) {
        LinkedHashMap<Section, List<Row>> sections = new LinkedHashMap<>();
        for (Section section : Section.values()) {
            List<Row> rows = new ArrayList<>();
            for (String key : section.keys) {
                AetherOverview.Limit limit = limit(overview, key);
                if (limit != null) {
                    rows.add(new Row(section, limit));
                }
            }
            if (!rows.isEmpty()) {
                sections.put(section, rows);
            }
        }
        return sections;
    }

    /** Null for none. */
    public static Row row(AetherOverview overview, String key) {
        for (List<Row> rows : sections(overview).values()) {
            for (Row row : rows) {
                if (row.key.equals(key)) {
                    return row;
                }
            }
        }
        return null;
    }

    private static AetherOverview.Limit limit(AetherOverview overview, String key) {
        for (AetherOverview.Limit limit : overview.limits) {
            if (limit.key.equals(key)) {
                return limit;
            }
        }
        return null;
    }

    public static int count(AetherOverview overview) {
        int count = 0;
        for (List<Row> rows : sections(overview).values()) {
            count += rows.size();
        }
        return count;
    }
}
