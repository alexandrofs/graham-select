package afsdigital.grahamselect.common.user.domain.events;

import java.util.Set;

/**
 * Broadcast Kafka ({@code user-data-purged}) publicado após o commit do expurgo de conta, para que
 * cada pod encerre sessões em memória (SSE, requisições de IA). Somente IDs técnicos, sem PII.
 */
public record UserDataPurgedMessage(Long userId, Set<String> userIdentifiers) {
}
