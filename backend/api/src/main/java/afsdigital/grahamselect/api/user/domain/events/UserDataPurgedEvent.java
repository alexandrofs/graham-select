package afsdigital.grahamselect.api.user.domain.events;

import java.util.Set;

/**
 * Publicado pelo expurgo de conta (LGPD). Tratado após o commit para encerrar sessões em memória
 * (SSE, requisições de IA em voo) do usuário expurgado.
 */
public record UserDataPurgedEvent(Long userId, Set<String> userIdentifiers) {
}
