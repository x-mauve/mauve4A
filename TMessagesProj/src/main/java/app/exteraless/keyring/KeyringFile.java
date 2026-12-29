package app.exteraless.keyring;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** One JSON file that is always whole: the old one or the new one. */
final class KeyringFile {

    interface Check {
        void run(JsonObject written) throws Exception;
    }

    private final File file;
    private final File temporary;

    KeyringFile(File file) {
        this.file = file;
        temporary = new File(file.getPath() + ".tmp");
    }

    /** Null when there is no file. */
    JsonObject read() throws IOException {
        return file.exists() ? parse(file) : null;
    }

    /** The old file stays unless the new one is on the disk and passes {@code check}, which may be null. */
    void write(JsonObject data, Check check) throws IOException {
        File directory = file.getParentFile();
        if (directory != null && !directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("can't make the directory");
        }
        try {
            try (FileOutputStream out = new FileOutputStream(temporary)) {
                out.write(data.toString().getBytes(StandardCharsets.UTF_8));
                out.flush();
                // Without this a power cut can leave the renamed file empty
                out.getFD().sync();
            }
            JsonObject written = parse(temporary);
            if (check != null) {
                try {
                    check.run(written);
                } catch (Exception e) {
                    throw new IOException("check failed", e);
                }
            }
            if (!temporary.renameTo(file)) {
                throw new IOException("can't rename");
            }
        } finally {
            temporary.delete();
        }
    }

    void delete() {
        temporary.delete();
        file.delete();
    }

    private static JsonObject parse(File from) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(from)) {
            byte[] buffer = new byte[4096];
            for (int read; (read = in.read(buffer)) != -1; ) {
                bytes.write(buffer, 0, read);
            }
        }
        try {
            return JsonParser.parseString(new String(bytes.toByteArray(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            // The message of the parser may quote the file
            throw new IOException("broken file: " + e.getClass().getSimpleName());
        }
    }
}
