---
title: "Addendum — PRD Kerno: Gestão Operacional de Carteiras"
created: 2026-12-05
updated: 2026-12-05
related: ./prd.md
---

# Addendum — PRD Kerno: Gestão Operacional de Carteiras

Seções na ordem: decisões e dados para a arquitetura, pesquisa de apoio e itens de backlog.

## Leitura das colunas do extrato do Kinvo (para arquitetura)

Estrutura descrita no addendum do brief (2026-12-05). Mapeamento a validar contra o arquivo real:
- **Data** (texto `dd/mm/aaaa`) → data do lançamento.
- **Produto** → ticker (renda variável) ou nome do ativo (renda fixa) — FR-1.5.
- **Tipo** → macroclasse e subtipo — FR-1.6.
- **Descrição** → tipo de movimento e direção; proporção de bonificação, desdobramento e grupamento lida do texto — FR-1.7.
- **Instituição** → corretora, após normalização — FR-1.8.
- **Quantidade** → quantidade (sempre positiva; o sinal sai da Descrição).
- **Valor** → preço unitário; **Valor Total** → valor do lançamento (para proventos, o valor líquido recebido).
- **Custo** (raro) → custo atribuído de bonificação, quando presente; ausente, o custo atribuído vem da agenda de mercado.
- **Câmbio** e **Conexão** (vazios no arquivo analisado) → ignorados.

## Itens adiados para a arquitetura (triagem de 2026-12-05)

Achados médios/baixos das revisões (`review-rubric.md`, `review-adversarial.md`) que não bloqueiam o PRD. Responsável: arquitetura (Winston); revisitar ao escrever o documento de arquitetura.
- Concorrência entre rotina diária, importação e edição em lote (M8): bloqueio/ordem de execução.
- Segurança do upload xlsx (M9): tamanho máximo, tipo, sanitização do nome (`Paths.get(filename).getFileName()`), descarte após processamento (NFR-7).
- Push semanal × D+1 (M4): pagamentos de sexta lançados no sábado entram no push da semana seguinte.
- Calendário de "dia útil" e "D+1" (B2): calendário B3, fuso `America/Sao_Paulo`.
- Ganho de capital: confirmar a funcionalidade existente (brownfield) e adequá-la à combinação carteira + CPF + ativo (FR-2.4).
- Medição das métricas SM/CM: eventos de telemetria (importação concluída, desfeita, produto ignorado, push desligado).

## Push nativo (F8)

Hoje o Kerno só tem web push (`features/notifications`, `RegisterWebPushSubscriptionUseCase`); não há push nativo Android/iOS. Os pushes de F8 são só nativos (decisão de 2026-12-05), o que exige nova infraestrutura (ex.: FCM/APNs, registro de token por dispositivo) — a definir na arquitetura, incluindo o expurgo LGPD dos tokens (NFR-7).

## Migração de dados existentes

Não há usuários em produção hoje (discovery 2026-12-05). A migração de lançamentos sem carteira e de metas por tag (`allocation_goals`/`graham_recommendations`, changelog 31) é só técnica: nova migration Liquibase incremental e idempotente, sem fluxo de usuário.

## Tipos de provento — pesquisa e estado atual (2026-12-05)

- **Código atual:** `CorporateEventType` tem DIVIDENDO, JCP, RENDIMENTO, BONIFICACAO e DESDOBRAMENTO. Faltam GRUPAMENTO, AMORTIZACAO e RESTITUICAO_CAPITAL. Fontes de agenda hoje: Brapi e crawler CVM (este sem prova contra a fonte real). A CVM é a fonte-alvo; a Brapi fica como fonte secundária de proventos até um spike validar uma fonte CVM estruturada, e só então sai da agenda (arquitetura, AD-17). `DividendAnnouncement` já calcula `netValue` com 15% de IRRF no JCP. As macroclasses (`MacroClass`) são ACOES_BR, FIIS, RENDA_FIXA, INTERNACIONAL e CRIPTO.
- **BDRs:** o administrador no Brasil converte o câmbio, desconta os impostos do exterior (ex.: 30% retidos nos EUA) e paga em reais, então o valor da agenda no exterior difere do que cai na conta. Decisão final: dividendos de BDR ficam fora da rotina automática neste ciclo (FR-4.13). Fonte: [B3 Bora Investir — BDRs pagam dividendos](https://borainvestir.b3.com.br/tipos-de-investimentos/renda-variavel/bdrs/bdrs-pagam-dividendos-entenda-como-funciona/).
- **ETFs de distribuição:** listados na B3 desde 2023; o gestor define a periodicidade (mínimo de 30 dias), e o administrador retém 15% de IR. Fontes: [B3 — ETFs que pagam proventos](https://www.b3.com.br/pt_br/noticias/etfs-que-pagam-proventos-podem-ser-listados-na-b3-a-partir-de-30-de-janeiro.htm), [B3 Bora Investir — tributação de ETF e BDR](https://borainvestir.b3.com.br/tipos-de-investimentos/renda-variavel/etfs/tributacao-etf-e-bdr/).
- **Amortização de FII:** devolve capital, não é lucro, e reduz o custo médio (FR-4.11). A B3 a mostra na aba de proventos, mas plataformas como o MeusDividendos a tratam como correção do preço médio. Fontes: [Suno](https://www.suno.com.br/noticias/?p=671483), [MeusDividendos — comunidade](https://www.meusdividendos.com/comunidade/post/amortizacao-e-restituicao-de-capital-mtyj7xkp), [B3 Bora Investir — rendimentos de FII](https://borainvestir.b3.com.br/glossario/rendimentos-fii/).

## Agente de IA de diagnóstico de problemas (ideia do Alex, discovery 2026-12-05)

**Status: backlog** — fora do ciclo de lançamento. Decisões já tomadas para quando entrar:
- Primeira versão só explica e orienta; quem corrige é o usuário.
- Abre ticket para o time quando identifica falha do Kerno.
- Avalia os prints recebidos e recusa os que contêm dados sensíveis.

Mecanismo imaginado, a detalhar em arquitetura:
- Entrada: relato do usuário + print(s) como evidência.
- Fontes que o agente poderia consultar: lançamentos e eventos do próprio usuário, logs da aplicação (ex.: da importação e da rotina de proventos) e a internet (ex.: agenda de proventos, fatos relevantes) para confirmar o que aconteceu.
- Saídas: explicação do ocorrido; orientação ao usuário quando for erro dele (ex.: digitação); abertura de ticket para o time quando for falha do Kerno.
