package afsdigital.grahamselect.common.ai.domain.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiFeedbackRatingTest {

    @Test
    void shouldParseKnownRatingsCaseInsensitively() {
        assertThat(AiFeedbackRating.parse("USEFUL")).contains(AiFeedbackRating.USEFUL);
        assertThat(AiFeedbackRating.parse(" not_useful ")).contains(AiFeedbackRating.NOT_USEFUL);
    }

    @Test
    void shouldRejectUnknownBlankOrNullRatings() {
        assertThat(AiFeedbackRating.parse("MAYBE")).isEmpty();
        assertThat(AiFeedbackRating.parse("  ")).isEmpty();
        assertThat(AiFeedbackRating.parse(null)).isEmpty();
    }

    @Test
    void shouldKeepLegacyCacheEntryConstructorWithoutFeedback() {
        AiDiagnosticCacheEntry entry = new AiDiagnosticCacheEntry(
                1L, 2L, "hash", "model", "v1", "{}", null, null
        );
        assertThat(entry.feedbackRating()).isNull();
        assertThat(entry.feedbackCreatedAt()).isNull();
    }
}
