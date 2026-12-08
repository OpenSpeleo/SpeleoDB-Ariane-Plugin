package org.speleodb.ariane.plugin.speleodb;

import java.io.File;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.PATHS;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.TML;
import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.UPLOAD;

/** Prepares the exact bytes that will be handed to Ariane. */
final class TmlSurveyFile {
    private TmlSurveyFile() {}

    static final class InvalidSurvey extends IOException {
        private static final long serialVersionUID = 1L;

        InvalidSurvey(String message) {
            super(message);
        }

        InvalidSurvey(Exception cause) {
            super(TML.INVALID + " " + cause.getMessage(), cause);
        }
    }

    static Path canonicalPath(String id) {
        if (id == null || id.isBlank() || id.equals(".") || id.equals("..")
                || id.contains("/") || id.contains("\\") || id.contains(":")) {
            throw new IllegalArgumentException(TML.INVALID_PROJECT_ID);
        }
        return Path.of(PATHS.SDB_PROJECT_DIR).resolve(id + PATHS.TML_FILE_EXTENSION);
    }

    static Path destination(String id, File active, boolean uncertain) throws IOException {
        Path canonical = canonicalPath(id);
        if (!uncertain) {
            if (!isActive(canonical, active)) {
                return canonical;
            }
            Path alternate = canonical.resolveSibling(id + TML.ALTERNATE_SUFFIX);
            if (!isActive(alternate, active)) {
                return alternate;
            }
        }
        // Either file may be open after a timeout, or both names may refer to the active file.
        return canonical.resolveSibling(id + "-" + java.util.UUID.randomUUID() + PATHS.TML_FILE_EXTENSION);
    }

    private static boolean isActive(Path candidate, File active) throws IOException {
        if (active == null) {
            return false;
        }
        Path path = active.toPath().toAbsolutePath().normalize();
        return path.equals(candidate) || (Files.exists(candidate) && Files.exists(path) && Files.isSameFile(candidate, path));
    }

    static Path stage(InputStream input, Path destination) throws IOException {
        Files.createDirectories(destination.getParent());
        Path staged = Files.createTempFile(destination.getParent(), ".load-", ".tmp");
        try {
            Files.copy(limited(input, UPLOAD.MAX_COMPRESSED_BYTES), staged, StandardCopyOption.REPLACE_EXISTING);
            validate(staged);
            return Files.move(staged, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    // Count bytes actually read. ZIP entry sizes can be missing or incorrect.
    private static InputStream limited(InputStream source, long maximum) {
        return new FilterInputStream(source) {
            private long consumed;

            private void count(int bytes) throws IOException {
                if (bytes > 0 && (consumed += bytes) > maximum) {
                    throw new IOException(TML.SIZE_LIMIT.formatted(maximum));
                }
            }

            @Override
            public int read() throws IOException {
                int value = super.read();
                count(value < 0 ? 0 : 1);
                return value;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                int bytes = super.read(buffer, offset, length);
                count(bytes);
                return bytes;
            }
        };
    }

    static void validate(Path file) throws IOException {
        validate(file, TML.MAX_XML_BYTES);
    }

    static void validate(Path file, long maxXmlBytes) throws IOException {
        // Ariane reads the first local ZIP entry (normally Data.xml), including in v2 archives.
        try (var input = new ZipInputStream(Files.newInputStream(file))) {
            if (input.getNextEntry() == null) {
                throw new InvalidSurvey(TML.INVALID);
            }
            var factory = XMLInputFactory.newDefaultFactory();
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            var xml = factory.createXMLStreamReader(limited(input, maxXmlBytes));
            try {
                inspect(xml);
            } finally {
                xml.close();
            }
        } catch (XMLStreamException e) {
            if (e.getNestedException() instanceof IOException cause && !(cause instanceof ZipException)) {
                throw cause;
            }
            throw new InvalidSurvey(e);
        } catch (ZipException e) {
            throw new InvalidSurvey(e);
        }
    }

    private static void inspect(XMLStreamReader xml) throws XMLStreamException, IOException {
        int depth = 0;
        boolean legacy = false;
        boolean data = false;
        boolean record = false;
        boolean hasRecords = false;
        boolean hasStart = false;
        boolean type = false;
        int matched = 0;
        while (xml.hasNext()) {
            int event = xml.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                depth++;
                String name = xml.getNamespaceURI() == null ? xml.getLocalName() : "";
                if (depth == 1) {
                    legacy = TML.LEGACY_ROOT.equals(name);
                    if (!legacy && !TML.ROOT.equals(name)) {
                        throw new InvalidSurvey(TML.INVALID);
                    }
                } else if (depth == 2) {
                    data = !legacy && TML.DATA.equals(name);
                } else if (depth == 3) {
                    record = data && TML.RECORD.equals(name);
                    hasRecords |= record;
                } else if (depth == 4) {
                    type = record && TML.TYPE.equals(name);
                    matched = 0;
                } else if (type) {
                    throw new InvalidSurvey(TML.INVALID);
                }
            } else if (type && xml.isCharacters() && matched >= 0) {
                for (int i = 0; i < xml.getTextLength(); i++) {
                    if (matched == TML.START.length()
                            || xml.getTextCharacters()[xml.getTextStart() + i] != TML.START.charAt(matched)) {
                        matched = -1;
                        break;
                    }
                    matched++;
                }
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                if (type && depth == 4) {
                    hasStart |= matched == TML.START.length();
                    type = false;
                }
                depth--;
            } else if (event == XMLStreamConstants.DTD) {
                throw new InvalidSurvey(TML.INVALID);
            }
        }
        if (hasRecords && !hasStart) {
            throw new InvalidSurvey(TML.MISSING_START);
        }
    }
}
