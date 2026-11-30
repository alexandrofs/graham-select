package afsdigital.grahamselect.valuation.application.repository;

import java.util.Set;

/** Tickers com posição ativa na custódia de um usuário, já normalizados (maiúsculos, sem sufixo fracionário). */
public interface UserCustodyTickerPort {

    Set<String> findActiveTickersByUserId(Long userId);
}
