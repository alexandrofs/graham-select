package afsdigital.grahamselect.common.user.application.repository;

import java.time.LocalDateTime;
import java.util.Collection;

/**
 * Tombstones (apenas IDs técnicos, sem PII) de usuários/CPFs expurgados (LGPD / FR5).
 * Consultados por consumers Kafka e requisições de IA em voo para não regravar dados expurgados.
 */
public interface PurgedSubjectPort {

    void recordUserPurged(Collection<String> userIdentifiers);

    /** Remove o tombstone USER de um google_sub/ID (novo cadastro com o mesmo sub após expurgo). */
    void clearUserTombstone(String userIdentifier);

    void recordProfilePurged(String profileId);

    boolean isUserPurged(String userIdentifier);

    boolean isProfilePurged(String profileId);

    int deleteOlderThan(LocalDateTime cutoff);
}
