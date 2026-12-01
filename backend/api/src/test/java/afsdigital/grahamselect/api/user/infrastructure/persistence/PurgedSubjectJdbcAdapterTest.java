package afsdigital.grahamselect.api.user.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PurgedSubjectJdbcAdapterTest {

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final PurgedSubjectJdbcAdapter adapter = new PurgedSubjectJdbcAdapter(jdbcTemplate);

    @Test
    void shouldIgnoreDuplicateKeyOnConcurrentPurge() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatCode(() -> adapter.recordUserPurged(List.of("sub-1"))).doesNotThrowAnyException();
    }

    @Test
    void shouldDeleteUserTombstoneOnClear() {
        adapter.clearUserTombstone("sub-1");

        verify(jdbcTemplate).update(
                "DELETE FROM purged_subjects WHERE subject_type = ? AND subject_id = ?", "USER", "sub-1");
    }
}
