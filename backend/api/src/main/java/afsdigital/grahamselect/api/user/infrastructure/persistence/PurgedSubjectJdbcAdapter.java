package afsdigital.grahamselect.api.user.infrastructure.persistence;

import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;

/**
 * Tombstones LGPD em {@code purged_subjects} (somente IDs técnicos). Tabela isenta do
 * {@link UserDataPurgeAdapter}: não contém PII e tem TTL de 30 dias limpo pelo AccountPurgeScheduler.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PurgedSubjectJdbcAdapter implements PurgedSubjectPort {

    static final String TYPE_USER = "USER";
    static final String TYPE_PROFILE = "PROFILE";

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void recordUserPurged(Collection<String> userIdentifiers) {
        if (userIdentifiers == null) {
            return;
        }
        for (String identifier : userIdentifiers) {
            record(TYPE_USER, identifier);
        }
    }

    @Override
    @Transactional
    public void clearUserTombstone(String userIdentifier) {
        if (userIdentifier == null || userIdentifier.isBlank()) {
            return;
        }
        int removed = jdbcTemplate.update(
                "DELETE FROM purged_subjects WHERE subject_type = ? AND subject_id = ?", TYPE_USER, userIdentifier);
        if (removed > 0) {
            log.info("LGPD Purge: tombstone USER removido por novo cadastro do mesmo identificador");
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void recordProfilePurged(String profileId) {
        record(TYPE_PROFILE, profileId);
    }

    @Override
    public boolean isUserPurged(String userIdentifier) {
        return exists(TYPE_USER, userIdentifier);
    }

    @Override
    public boolean isProfilePurged(String profileId) {
        return exists(TYPE_PROFILE, profileId);
    }

    @Override
    @Transactional
    public int deleteOlderThan(LocalDateTime cutoff) {
        return jdbcTemplate.update("DELETE FROM purged_subjects WHERE purged_at < ?", cutoff);
    }

    private void record(String type, String subjectId) {
        if (subjectId == null || subjectId.isBlank() || exists(type, subjectId)) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "INSERT INTO purged_subjects (subject_type, subject_id, purged_at) VALUES (?, ?, ?)",
                    type, subjectId, LocalDateTime.now(ZoneOffset.UTC));
            log.info("LGPD Purge: tombstone registrado type={}", type);
        } catch (DuplicateKeyException e) {
            log.info("LGPD Purge: tombstone já existente (expurgo concorrente) type={}", type);
        }
    }

    private boolean exists(String type, String subjectId) {
        if (subjectId == null || subjectId.isBlank()) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM purged_subjects WHERE subject_type = ? AND subject_id = ?",
                Integer.class, type, subjectId);
        return count != null && count > 0;
    }
}
