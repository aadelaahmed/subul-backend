package app.subul.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class SearchTextTest {

    @Test
    void arabicWrittenDifferentlyComparesTheSame() {
        assertThat(SearchText.normalize("التَّوبة")).isEqualTo(SearchText.normalize("التوبه"));
        assertThat(SearchText.normalize("الإستقامة")).isEqualTo("الاستقامه");
        assertThat(SearchText.normalize("آمال أمل")).isEqualTo("امال امل");
        assertThat(SearchText.normalize("صبـــر")).isEqualTo("صبر");
        assertThat(SearchText.normalize("مستشفى سؤال شاطئ")).isEqualTo("مستشفي سوال شاطي");
        assertThat(SearchText.normalize("الحلقة ١٢ و۳")).isEqualTo("الحلقه 12 و3");
        assertThat(SearchText.normalize("  YouTube \t Music  ")).isEqualTo("youtube music");
        assertThat(SearchText.normalize(null)).isEmpty();
    }

    @Test
    void everyWordMustAppear_inAnyOrderAndAnyField() {
        List<String> words = SearchText.words("ذنب  التوبه");
        assertThat(words).containsExactly("ذنب", "التوبه");
        assertThat(SearchText.matches(words, "التَّوبة", null, "للي وقع في ذنب")).isTrue();
        assertThat(SearchText.matches(words, "التوبة")).isFalse();
        assertThat(SearchText.matches(SearchText.words("   "), "anything")).isFalse();
    }
}
