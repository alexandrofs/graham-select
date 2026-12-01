package afsdigital.grahamselect.api.user.infrastructure.persistence;

import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import afsdigital.grahamselect.common.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserDataPurgeAdapterBackfillTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PurgedSubjectPort tombstones = mock(PurgedSubjectPort.class);
    private final PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
    private final UserDataPurgeAdapter adapter = new UserDataPurgeAdapter(
            jdbc, mock(UserRepository.class), tombstones, mock(ApplicationEventPublisher.class), txManager);

    UserDataPurgeAdapterBackfillTest() {
        when(txManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }

    private Map<String, Object> candidate(String id, String master) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", id);
        row.put("master_user_id", master);
        return row;
    }

    private void listCandidates(List<Map<String, Object>> rows) {
        when(jdbc.queryForList("SELECT id, master_user_id FROM family_profiles WHERE is_active = false"))
                .thenReturn(rows);
    }

    private void lockResult(String profileId, List<String> result) {
        when(jdbc.queryForList(contains("FOR UPDATE"), eq(String.class), eq(profileId))).thenReturn(result);
    }

    @Test
    void shouldSkipProfileReactivatedBetweenListingAndLock() {
        String id = UUID.randomUUID().toString();
        listCandidates(List.of(candidate(id, "owner")));
        lockResult(id, List.of());

        int purged = adapter.purgeInactiveProfiles();

        assertThat(purged).isZero();
        verify(jdbc, never()).update(anyString(), any(Object[].class));
        verify(tombstones, never()).recordProfilePurged(anyString());
    }

    @Test
    void shouldContinueWithRemainingProfilesWhenOneFails() {
        String bad = UUID.randomUUID().toString();
        String good = UUID.randomUUID().toString();
        listCandidates(List.of(candidate(bad, "owner"), candidate(good, "owner")));
        lockResult(bad, List.of(bad));
        lockResult(good, List.of(good));
        doThrow(new IllegalStateException("fk")).when(jdbc).update(contains("DELETE FROM trades"), eq(bad));

        int purged = adapter.purgeInactiveProfiles();

        assertThat(purged).isEqualTo(1);
        verify(tombstones).recordProfilePurged(good);
        verify(tombstones, never()).recordProfilePurged(bad);
    }

    @Test
    void shouldIgnoreCandidateRowsWithoutIdOrOwner() {
        listCandidates(List.of(candidate(null, "owner"), candidate(UUID.randomUUID().toString(), null)));

        assertThat(adapter.purgeInactiveProfiles()).isZero();
        verify(tombstones, never()).recordProfilePurged(anyString());
    }
}
