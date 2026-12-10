package org.speleodb.ariane.plugin.speleodb;

import static org.speleodb.ariane.plugin.speleodb.SpeleoDBConstants.SEARCH;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/** Built once per project or query. Keeps the original display name untouched. */
record ProjectSearchKey(String compact, List<String> words) {
    static ProjectSearchKey from(String text) {
        String folded = Normalizer.normalize(text, Normalizer.Form.NFKD).toUpperCase(Locale.ROOT);
        // Common Latin spellings whose letters have no Unicode compatibility decomposition.
        folded = folded.replace("Æ", "AE").replace("Œ", "OE").replace('Ø', 'O').replace('Ł', 'L')
                .replace('Đ', 'D').replace('Ð', 'D').replace("Þ", "TH");
        folded = SEARCH.ACCENTS.matcher(folded).replaceAll("");
        folded = SEARCH.APOSTROPHES.matcher(folded).replaceAll("");
        String spaced = SEARCH.SEPARATORS.matcher(folded).replaceAll(" ").trim();
        return new ProjectSearchKey(spaced.replace(" ", ""), List.of(spaced.split(" ")));
    }

    boolean matches(ProjectSearchKey query) {
        if (compact.contains(query.compact)) {
            return true;
        }
        for (String term : query.words) {
            if (!compact.contains(term) && !hasSimilarWord(term)) {
                return false;
            }
        }
        return true;
    }

    private boolean hasSimilarWord(String term) {
        if (term.codePointCount(0, term.length()) < SEARCH.MIN_TYPO_LENGTH) {
            return false;
        }
        for (String word : words) {
            if (oneEditApart(term, word)) {
                return true;
            }
        }
        return false;
    }

    /** Accept a single insertion, deletion, substitution or adjacent transposition. */
    private static boolean oneEditApart(String a, String b) {
        if (Math.abs(a.length() - b.length()) > Character.charCount(Character.MAX_CODE_POINT)) {
            return false;
        }
        // Remove the common prefix and suffix on whole Unicode character boundaries.
        int start = 0;
        int aEnd = a.length();
        int bEnd = b.length();
        while (start < aEnd && start < bEnd && a.codePointAt(start) == b.codePointAt(start)) {
            start += Character.charCount(a.codePointAt(start));
        }
        while (aEnd > start && bEnd > start && a.codePointBefore(aEnd) == b.codePointBefore(bEnd)) {
            int width = Character.charCount(a.codePointBefore(aEnd));
            aEnd -= width;
            bEnd -= width;
        }
        int aCount = a.codePointCount(start, aEnd);
        int bCount = b.codePointCount(start, bEnd);
        if (aCount <= 1 && bCount <= 1) {
            return true;
        }
        return aCount == 2 && bCount == 2
                && a.codePointAt(start) == b.codePointBefore(bEnd)
                && b.codePointAt(start) == a.codePointBefore(aEnd);
    }
}
