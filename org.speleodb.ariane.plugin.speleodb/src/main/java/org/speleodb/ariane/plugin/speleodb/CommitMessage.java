package org.speleodb.ariane.plugin.speleodb;

import java.util.regex.Pattern;

import org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.UPLOAD;

final class CommitMessage {
    // Python's Unicode whitespace also includes the four ASCII information separators.
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\x1c-\\x1f]+", Pattern.UNICODE_CHARACTER_CLASS);

    private CommitMessage() { }

    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return WHITESPACE.matcher(text).replaceAll(space -> {
            if (space.start() == 0 || space.end() == text.length()) {
                return "";
            }
            String run = space.group();
            return run.indexOf('\n') >= 0 ? ". " : run;
        });
    }

    static int length(String text) {
        String normalized = normalize(text);
        return normalized.codePointCount(0, normalized.length());
    }

    static String forUpload(String text) {
        String normalized = normalize(text);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(UPLOAD.MESSAGE_REQUIRED);
        }
        if (normalized.codePointCount(0, normalized.length()) > UPLOAD.MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException(UPLOAD.MESSAGE_TOO_LONG);
        }
        return normalized;
    }
}
