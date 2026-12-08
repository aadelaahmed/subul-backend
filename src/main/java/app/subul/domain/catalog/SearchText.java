package app.subul.domain.catalog;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Text matching for the admin's search (NEXT-TASKS N8): Arabic written in different ways still matches.
 * <ul>
 *   <li>tashkeel and the tatweel are ignored: «التَّوبة» and «التوبة», «صبـــر» and «صبر»;</li>
 *   <li>the alef forms are one letter (أ إ آ ٱ → ا), and so are ة / ه, ى / ي, ؤ → و, ئ → ي;</li>
 *   <li>Arabic-Indic digits are digits (١٢ = 12); Latin letters ignore case;</li>
 *   <li>a query of several words matches when every word appears, in any order and any field.</li>
 * </ul>
 */
public final class SearchText {

    private SearchText() {
    }

    /** The text as it is compared: the rules above, with runs of spaces made one. */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= 'ً' && c <= 'ٟ') || c == 'ٰ' || c == 'ـ') {
                continue; // tashkeel, the superscript alef, the tatweel
            }
            out.append(switch (c) {
                case 'أ', 'إ', 'آ', 'ٱ' -> 'ا';
                case 'ة' -> 'ه';
                case 'ى' -> 'ي';
                case 'ؤ' -> 'و';
                case 'ئ' -> 'ي';
                default -> c >= '٠' && c <= '٩' ? (char) ('0' + c - '٠')
                        : c >= '۰' && c <= '۹' ? (char) ('0' + c - '۰')
                        : Character.isWhitespace(c) ? ' ' : c;
            });
        }
        return out.toString().toLowerCase(Locale.ROOT).replaceAll(" {2,}", " ").strip();
    }

    /** The query's words, normalized; empty when it has none. */
    public static List<String> words(String query) {
        String q = normalize(query);
        return q.isEmpty() ? List.of() : Arrays.asList(q.split(" "));
    }

    /** Every word appears in at least one of the fields (null fields are skipped). */
    public static boolean matches(List<String> words, String... fields) {
        if (words.isEmpty()) {
            return false;
        }
        String all = String.join(" ", Arrays.stream(fields).filter(Objects::nonNull).map(SearchText::normalize).toList());
        return words.stream().allMatch(all::contains);
    }
}
