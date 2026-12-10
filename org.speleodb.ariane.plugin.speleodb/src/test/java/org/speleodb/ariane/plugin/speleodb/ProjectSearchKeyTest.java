package org.speleodb.ariane.plugin.speleodb;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Project name matching")
class ProjectSearchKeyTest {
    @ParameterizedTest(name = "{0} matches {1}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            O'ho Túcha                 | oho
            O’ho Tucha                 | OHOTU
            Oʼho Tucha                 | HoTuCh
            O‘ho Ｔｕｃｈａ               | TUCHA o’ho
            O＇ho Tucha                | OHO
            Oʻho Tucha                 | oho
            O`ho Tucha                 | oho
            Oʹho Tucha                 | oho
            İnci Mağarası              | inci magarasi
            Cañón de la Peña           | CANON pena
            CENOTÉ                     | enote
            Grotta di Straße           | STRASSE
            STRASSE                    | straße
            Gouffre de l’Œil           | loei
            Ægir / Øst                 | aegir ost
            Łódź                       | lod
            Þór                        | thor
            Đá Đỏ                      | da do
            Norðurgjá                  | nordurgja
            ΟΔΟΣ                       | οδός
            Οδός Άνω                   | οδοσ ανω
            Sima Ａ－０３               | a_03
            Gouffre du Souﬄet          | soufflet
            洞窟 北口                    | 北口 洞
            Верхняя-Пещера             | пещ верх
            Système 𐐀𐐁𐐂𐐃                 | 𐐨𐐪𐐩𐐫
            Cenote Northwest 17        | 17 wes cen
            O'ho Tucha Cenote          | cenote tuhca oho
            O'ho Tucha Cenote          | ceonte tusha
            Main Shaft                 | shaft mai
            Cave-009                   | e00
            A B                        | a b
            """)
    @DisplayName("Matches name fragments, word combinations and international spellings")
    void matchesName(String name, String query) {
        assertThat(matches(name, query)).isTrue();
    }

    @ParameterizedTest(name = "{0} excludes {1}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            O'ho Tucha               | ozo
            O'ho Tucha               | tchaq
            O'ho Tucha               | hctu
            O'ho Tucha               | tucha south
            O'ho Tucha               | oho north tucha
            North                    | nth
            103                      | 130
            𐐀𐐁𐐂                      | 𐐨𐐪𐐩
            Cenote East              | ceonte west
            Deepwater                | depaw
            A                        | aaaa
            ---                      | x
            """)
    @DisplayName("Rejects missing terms, short typos and multiple edits to one word")
    void rejectsName(String name, String query) {
        assertThat(matches(name, query)).isFalse();
    }

    @Test
    @DisplayName("Word order cannot hide a missing term and each word can be abbreviated")
    void matchesAllWordOrders() {
        for (String first : List.of("upper", "cen", "west")) {
            for (String second : List.of("upper", "cen", "west")) {
                for (String third : List.of("upper", "cen", "west")) {
                    if (Set.copyOf(List.of(first, second, third)).size() == 3) {
                        String query = first + " " + second + " " + third;
                        assertThat(matches("Cenote—Upper West", query)).as(query).isTrue();
                        assertThat(matches("Cenote—Upper West", query + " deep")).as(query).isFalse();
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("Every contiguous fragment can be typed across accents, apostrophes and boundaries")
    void matchesEverySubstring() {
        var key = ProjectSearchKey.from("O’ho—Tu\u0301cha / Annex_02");
        String plain = "ohotuchaannex02";
        for (int start = 0; start < plain.length(); start++) {
            for (int end = start + 1; end <= plain.length(); end++) {
                String query = plain.substring(start, end);
                assertThat(key.matches(ProjectSearchKey.from(query))).as(query).isTrue();
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "   ", "\t", "\n", "\u00a0", "\u2009", "-", "--", "_", "—", "–", "‑", "−",
            "/", "\\", ".", ":", "+", " & ", " /_-— ", "・", "\u00AD", "\u200B", "\u2060", "\uFEFF"})
    @DisplayName("A separator in either the project or the query can be typed, omitted or replaced")
    void separatorVariants(String separator) {
        String variant = "north" + separator + "east";
        assertThat(matches(variant, "northeast")).isTrue();
        assertThat(matches("North_East", variant)).isTrue();
        assertThat(matches(variant, "east nor")).isTrue();
        assertThat(matches(variant, "th ea")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "\t\n", " __— / . ", "’", "\u0301"})
    @DisplayName("An empty normalized query includes every project, even an unnamed one")
    void emptyQueries(String query) {
        assertThat(ProjectSearchKey.from(query).compact()).isEmpty();
        assertThat(matches("Cave", query)).isTrue();
        assertThat(matches("", query)).isTrue();
        assertThat(matches("", "cave")).isFalse();
    }

    @Test
    @DisplayName("Every short name/query pair agrees with independently enumerated single edits")
    void exhaustiveEditNeighborhood() {
        // Repetition exposes ambiguous edit positions. A supplementary letter tests UTF-16 boundaries.
        List<String> alphabet = List.of("a", "b", "𐐨");
        List<String> words = new ArrayList<>(List.of(""));
        List<String> level = List.of("");
        for (int length = 1; length <= 5; length++) {
            level = level.stream().flatMap(prefix -> alphabet.stream().map(prefix::concat)).toList();
            words.addAll(level);
        }
        List<ProjectSearchKey> keys = words.stream().map(ProjectSearchKey::from).toList();
        for (int i = 0; i < words.size(); i++) {
            String name = words.get(i);
            Set<String> edits = singleEdits(name, alphabet);
            for (int j = 0; j < words.size(); j++) {
                String query = words.get(j);
                boolean expected = name.contains(query)
                        || (query.codePointCount(0, query.length()) >= 4 && edits.contains(query));
                assertThat(keys.get(i).matches(keys.get(j))).as("name <%s>, query <%s>", name, query)
                        .isEqualTo(expected);
            }
        }
    }

    private static Set<String> singleEdits(String name, List<String> alphabet) {
        Set<String> edits = new HashSet<>();
        for (int i = 0; ; ) {
            String before = name.substring(0, i);
            String after = name.substring(i);
            for (String letter : alphabet) {
                edits.add(before + letter + after);
            }
            if (after.isEmpty()) {
                break;
            }
            int next = name.offsetByCodePoints(i, 1);
            String tail = name.substring(next);
            edits.add(before + tail);
            for (String letter : alphabet) {
                edits.add(before + letter + tail);
            }
            if (!tail.isEmpty()) {
                int end = name.offsetByCodePoints(next, 1);
                edits.add(before + name.substring(next, end) + name.substring(i, next) + name.substring(end));
            }
            i = next;
        }
        return edits;
    }

    private static boolean matches(String name, String query) {
        return ProjectSearchKey.from(name).matches(ProjectSearchKey.from(query));
    }
}
