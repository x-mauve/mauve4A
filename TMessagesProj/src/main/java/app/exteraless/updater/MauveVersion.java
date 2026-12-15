package app.exteraless.updater;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A mauve version like 0.5.0, 0.5.0-preview.2 or 0.5.0-rc.1 (preview < rc < final). */
public final class MauveVersion implements Comparable<MauveVersion> {

    public static final int STAGE_PREVIEW = 0, STAGE_RC = 1, STAGE_FINAL = 2;

    // find(), not matches(): tags, release names and APK names wrap the version in other text
    private static final Pattern PATTERN = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)(?:-(preview|rc)\\.(\\d+))?");

    public final int major, minor, patch, stage, stageNumber;

    private MauveVersion(int major, int minor, int patch, int stage, int stageNumber) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.stage = stage;
        this.stageNumber = stageNumber;
    }

    public static MauveVersion parse(String source) {
        if (source == null) {
            return null;
        }
        Matcher m = PATTERN.matcher(source);
        if (!m.find()) {
            return null;
        }
        String stage = m.group(4);
        return new MauveVersion(
                Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
                stage == null ? STAGE_FINAL : "rc".equals(stage) ? STAGE_RC : STAGE_PREVIEW,
                stage == null ? 0 : Integer.parseInt(m.group(5)));
    }

    public static MauveVersion parseFirst(String... sources) {
        for (String source : sources) {
            MauveVersion version = parse(source);
            if (version != null) {
                return version;
            }
        }
        return null;
    }

    /** "Mauve 0.4 Developer Preview 1" for 0.4.0-preview.1; the raw string if it doesn't parse. */
    public static String displayName(String raw) {
        MauveVersion version = parse(raw);
        return version != null ? version.displayName() : "Mauve " + raw;
    }

    @Override
    public int compareTo(MauveVersion other) {
        int[] a = {major, minor, patch, stage, stageNumber};
        int[] b = {other.major, other.minor, other.patch, other.stage, other.stageNumber};
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                return Integer.compare(a[i], b[i]);
            }
        }
        return 0;
    }

    public String tag() {
        String base = major + "." + minor + "." + patch;
        if (stage == STAGE_FINAL) {
            return base;
        }
        return base + (stage == STAGE_RC ? "-rc." : "-preview.") + stageNumber;
    }

    public String displayName() {
        StringBuilder sb = new StringBuilder("Mauve ").append(major).append('.').append(minor);
        if (patch != 0) {
            sb.append('.').append(patch);
        }
        if (stage == STAGE_PREVIEW) {
            sb.append(" Developer Preview ").append(stageNumber);
        } else if (stage == STAGE_RC) {
            sb.append(" Release Candidate ").append(stageNumber);
        }
        return sb.toString();
    }
}
