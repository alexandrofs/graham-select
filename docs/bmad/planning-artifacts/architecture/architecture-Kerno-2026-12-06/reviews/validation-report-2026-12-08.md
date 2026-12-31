# Relatório de validação — Spine Kerno: Gestão Operacional de Carteiras

- **Alvo:** `ARCHITECTURE-SPINE.md` (status `final`, atualizado 2026-12-07)
- **Data:** 2026-12-08 · **Modo:** Validate (spine não alterada)
- **Gate:** `lint_spine.py` (0 achados) + 4 revisores independentes em paralelo

## Veredito

**Não pronta para fatiar épicos — aprovável após um Update focado.** O paradigma (livro único + replay determinístico, dono por origem, pendência durável, trava por usuário) se sustenta e os furos críticos de 2026-12-06 foram fechados. Resta **1 crítico** (dono duplo da linha de evento) e um conjunto de **altos** concentrados nas bordas: expurgo de CPF fora do protocolo, identidade por ticker, ativos sem cotação na cota, push nativo sem ambiente e integrações externas não verificadas. Nenhum exige redesenho — todos se fecham apertando ADs existentes ou com 2–3 ADs novas.

| Revisor | Crítico | Alto | Médio | Baixo | Arquivo |
| --- | --- | --- | --- | --- | --- |
| Rubric walker | 0 | 6 | 10 | 6 | `validate-2026-12-08-rubric.md` |
| Atualidade técnica | 0 | 3 | 8 | 5 | `validate-2026-12-08-tech-currency.md` |
| Adversarial | 1 | 9 | 8 | 4 | `validate-2026-12-08-adversarial.md` |
| Integridade + LGPD | 0 | 6 | 14 | 9 | `validate-2026-12-08-data-integrity-lgpd.md` |
| **Bruto** | **1** | **24** | **40** | **24** | 89 achados (com sobreposição) |

Após deduplicação entre lentes: **1 crítico + 19 altos únicos** abaixo. Achados confirmados por mais de uma lente estão marcados com as IDs de origem. Os pontos marcados ✔ foram conferidos no código/manifesto por mim.

## Crítico

**K-1 · Linha de evento com dois donos** (ADV-1, + ADV-7, ADV-11) ✔
AD-14 (linha 156) diz que o delta de quantidade/custo por carteira é "calculado pelo motor", e o evento manual (linha 157) manda o `api` gravar o rateio por carteira; AD-11 proíbe o motor de escrever `MANUAL`/`IMPORTADO`. Após compra retroativa, o rateio gravado pelo `api` fica obsoleto ou o teste "replay do zero = replay de D" quebra; o modo fiscal e o gerencial divergem.
*Correção:* separar **fato** (evento por CPF + corretora, dono `api`/agenda) da **aplicação por carteira** (projeção do motor, nunca persistida como linha do livro).

## Altos

### Expurgo e LGPD
- **A-1 · Desvincular CPF e backfill fora do protocolo AD-21/AD-25** (RB-2, ADV-8, DI-4) ✔ — `UnlinkFamilyProfileUseCase.java:33` e `AccountPurgeScheduler.purgeInactiveFamilyProfiles` chamam `purgeProfileData` sem trava por usuário, sem `ledger_version`, sem pendência → posição fantasma/`FAILED`, cota soma CPF removido. *Correção:* todo caminho de `purgeProfileData` passa pelo protocolo de 7 passos; tombstone chaveado sem ambiguidade (CPF × `profile_id`).
- **A-2 · Tabelas novas sem `profile_id` sobrevivem ao expurgo por CPF** (DI-5) — `push_dispatch_items` (retrato com valor, `ON DELETE SET NULL`) e `ledger_notices`; visíveis pelo deep link. *Correção:* `profile_id` + cobertura em `purgeProfileData`.
- **A-3 · `AccountDeletionIT` não prova a lista da AD-21** (DI-6) — roda em H2 com Liquibase desligado; busca de órfãos só por `user_id`/`master_user_id`; tabelas sem entidade e `owner_user_id`/`profile_id` passam ilesas. *Correção:* AD-21 exige verificação por schema real (Testcontainers MySQL ou Liquibase em H2) e por todas as colunas-dono.
- **A-4 · Remoção de `master_user_id` vira `UNIQUE(cpf_digits)` global** (DI-1) ✔ — `uq_family_profiles_master_cpf` (changelog 29). Quebra FR-2.15 e vaza existência de CPF em outra conta. *Correção:* derrubar a constraint antes da coluna e recriar como `(owner_user_id, cpf_digits)`.

### Livro, replay e cota
- **A-5 · Pendências `COTACAO` apagadas sem processar** (ADV-2, DI médio) — sem `ledger_version`, a regra "apaga `version ≤ lida`" leva junto as que chegaram durante o cálculo; COTAHIST no meio do replay deixa cota/TWR erradas em silêncio. *Correção:* apagar por PK + `from_date` lidos.
- **A-6 · Ativos sem cotação não têm regra de valorização** (RB-4, DI-3) — RF (FR-1.15/1.16), previdência, internacional: compra entra como fluxo com patrimônio zero, TWR distorcida para sempre; RF não tem AD. *Correção:* AD nova de valorização (marcação manual/curva/custo) e de pendências de RF.
- **A-7 · Identidade por ticker vs `asset_id`** (ADV-5, RB médio, DI médio) — agenda reconcilia por (fonte, ticker), `market_price_daily` por (ticker, data). Troca de ticker gera provento em dobro, segundo push e perda de histórico. *Correção:* resolver ticker → `asset_id` na borda com aliases com vigência; chavear preço e anúncio por `asset_id`.
- **A-8 · Chave natural de `dividend_announcements` funde parcelas e duplica fontes** (DI-2) — `(ticker, com_date, type, rate)` + `BigDecimal.equals` sensível à escala → dois anúncios para o mesmo pagamento. *Correção:* `compareTo`/normalização de escala e chave com identificador de parcela.
- **A-9 · Dedup B3 linha a linha descarta execuções idênticas legítimas** (ADV-3) — segunda execução igual no mesmo arquivo some. *Correção:* dedup por (arquivo, ordinal) ou contagem por chave, como no Kinvo.
- **A-10 · FR-4.7 + reimportação Kinvo contam renda em dobro** (ADV-4).
- **A-11 · TWR salta no evento corporativo** (ADV-9) — data efetiva no intervalo (data-com/ex/crédito) contra cotação bruta. *Correção:* fixar a data efetiva = data-ex alinhada ao ajuste de cotação.
- **A-12 · Dry-run gerencial no `api` sem contrato de leitura** (ADV-6).

### Mensageria e entrega
- **A-13 · `market-events` publicado sem pendência durável; DLQs sem dono** (RB-3) — contradiz o paradigma "banco é verdade"; provento pode nunca aparecer (SM-3, NFR-5).
- **A-14 · Enxurrada de push para eventos históricos** (ADV-10) — sem corte temporal no disparo.
- **A-15 · Snapshot da IA e alertas "por carteira" e "somando carteiras" ao mesmo tempo** (RB-5) — linhas 94–95 do mapa da AD-9.

### Ambiente, rollout e integrações externas
- **A-16 · Push nativo (F8) sem ambiente móvel** (RB-6, RB-7, TC-1, TC-4, TC-5) — CI só gera web; sem `google-services.json`/`GoogleService-Info.plist`/APNs; Firebase Apple SDK 13 exige SPM + Xcode 26.2 e o app é CocoaPods; Firebase migra de tokens para FID; upgrade Firebase está em Deferred mas é pré-requisito. *Correção:* AD de entrega móvel (build, assinatura, distribuição, SPM) e trazer o upgrade para fora de Deferred.
- **A-17 · "Release única" sem flag vs deploy contínuo na `main`** (RB-1) ✔ — `deploy.yml` dispara em todo push na `main`. *Correção:* decidir branch de integração do épico ou feature flag.
- **A-18 · WhatsApp Graph API v21 expira em 21/01/2027** (TC-2) ✔ — único caminho do `TeamAlertPort` (`application.yml:85`); texto livre rejeitado fora da janela de 24h. *Correção:* v25/v26 + template utilitário aprovado.
- **A-19 · Spike CVM sem fonte estruturada real nem critério de saída** (TC-3) — dados.cvm.gov.br não tem dataset estruturado de proventos por ação nem de desdobramento/grupamento. *Correção:* candidatas nomeadas, prazo, critério de saída e fallback registrado na AD-17.

## Médios e baixos (resumo)

64 achados nos quatro arquivos. Destaques: `ApiErrorResponse` inexistente (o código usa `ProblemDetail`); `stock_price` × `market_price_daily` sem dono de leitura; FR-7.3 adiada sem emenda do PRD; Cerrado reapontado para tabelas inexistentes (`cerrado_wallet_settings` vs `tb_cerrado_*`); amortização > custo gera custo negativo; ponto de arredondamento do JCP ambíguo; Dart usa `toDouble()` em valores monetários; exclusão de carteira sem regra de dados; retenção de `import_session_rows` e DLQ; unicidade de tokens de push; Kafka sem PVC no Helm e piso de versão arquivado; CI sem Testcontainers MySQL+Kafka que a AD-24 pressupõe; MySQL 8.0.28 em teste vs 8.0.46+ em produção; termos B3 COTAHIST e plano/rota Brapi.

## Próximo passo sugerido

Rodar um **Update** da spine (IDs estáveis; emendar AD-11, AD-14, AD-17, AD-19, AD-20, AD-21, AD-24 e criar ADs para valorização de ativos sem cotação, identidade de ativo e entrega móvel), depois o recheck do gate.
