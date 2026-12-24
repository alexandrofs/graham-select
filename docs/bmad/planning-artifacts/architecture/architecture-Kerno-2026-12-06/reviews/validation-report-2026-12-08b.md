# Validação da espinha Kerno (2026-12-08, 2ª rodada)

Aprovável com ressalvas: nenhum achado crítico e sem necessidade de redesenho, mas os altos devem ser fechados em um Update antes de gerar épicos e histórias.

Lint determinístico: 0 achados. Conferi no repositório as duas afirmações de operação (mock no Helm e build.yml). Os demais cenários vêm da leitura da espinha e do código; nada foi executado. A espinha não foi alterada.

| Revisor | Crítico | Alto | Médio | Baixo |
|---|---|---|---|---|
| [Rubrica](validate-2026-12-08b-rubric.md) | 0 | 6 | 8 | 7 |
| [Adversarial](validate-2026-12-08b-adversarial.md) | 0 | 5 | 8 | 2 |
| [Atualidade técnica](validate-2026-12-08b-tech-currency.md) | 0 | 2 | 4 | 6 |
| [Dados e LGPD](validate-2026-12-08b-data-integrity-lgpd.md) | 0 | 3 | 11 | 6 |

## Altos (13 distintos, 16 antes de unir os repetidos)

### Importação e livro (AD-9, AD-14, AD-18)

**1. Venda processada antes da compra é recusada de vez** (AD-14/18/25; Rubrica, adversarial, dados; ação: Discutir)  
A B3 grava linha a linha na ordem de chegada; arquivo decrescente ou compra na DLQ faz a venda sumir e a posição ficar inflada.  
Correção: Validar a sessão inteira em ordem cronológica e definir o destino da venda reprovada.

**2. Importação sem idempotência por linha** (AD-18/12; Dados; ação: Autofix)  
Reentrega Kafka ou dupla confirmação do Kinvo duplica posição, preço médio e IR.  
Correção: Chave única sessão + linha e conferência do estado da sessão sob a trava.

**3. Editar e reimportar duplica** (AD-18; Adversarial; ação: Autofix)  
A deduplicação compara valores atuais: corrigir o preço e reenviar dobra a posição; provento excluído pode voltar.  
Correção: Comparar com a identidade original da linha importada e respeitar lápides.

**4. Sessão B3 pode ficar presa em RECEBENDO** (AD-18; Rubrica; ação: Autofix)  
Duplicata, recusa por plano ou venda reprovada não contam como gravadas nem DLQ; a sessão não pode ser desfeita.  
Correção: Estado terminal por linha, incluindo ignorada e recusada.

**5. Sem ordem canônica no mesmo dia** (AD-14; Adversarial; ação: Discutir)  
Preço médio e ganho mudam conforme a implementação; compra na data-ex pode ser multiplicada de novo.  
Correção: Fixar a ordem: evento, compra, venda, amortização, leilão (a confirmar).

**6. Corretora negativa e mudança de carteira sem validação** (AD-9/14; Adversarial; ação: Discutir)  
Venda em corretora sem saldo mantém provento sobre ações já vendidas; mover deixa combinação negativa.  
Correção: Validar saldo por posição na corretora na venda e na movimentação.

**7. Plano gratuito aceita venda sem a compra** (AD-22; Adversarial; ação: Decisão sua)  
A compra importada é descartada e a venda consome o lote antigo: ganho e IR errados sem aviso.  
Correção: Segue sua decisão e a FR-2.11; falta decidir o destino ou o aviso dessa venda.

**8. Substituição de provento IMPORTADO sem momento definido** (AD-11/14; Rubrica; ação: Discutir)  
Leituras diferentes da FR-4.7 frente ao corte da migração reescrevem o histórico de renda.  
Correção: Fixar quando a rotina substitui, em relação ao corte.

### Dados mestres e LGPD

**9. Expurgo de CPF deixa cota e resumo mensal** (AD-21/10/13; Dados; ação: Autofix)  
wallet_quota_daily e wallet_monthly_summary não têm profile_id; o patrimônio do CPF expurgado pode continuar visível.  
Correção: Registrar as carteiras afetadas antes de apagar e recalcular ou apagar os agregados.

**10. Tabela assets sem carga inicial nem dono de classificação** (AD-9/19; Rubrica; ação: Discutir)  
Nada diz quem grava macroclasse e subtipo; histórico COTAHIST de ticker ainda sem dono se perde.  
Correção: Definir seed, dono e política para tickers não cadastrados.

**11. Ninguém cria a "Minha carteira"** (AD-9 × FR-2.7; Rubrica; ação: Autofix)  
O titular é exigido antes da primeira carteira, mas todo usuário deveria começar com uma.  
Correção: Nomear quem cria e como é marcada.

### Operação (AD-24)

**12. Tirar o gatilho push desliga ITs da api e helm lint** (AD-24; Rubrica, técnica; ação: Autofix)  
build.yml roda só compile e mvn test; ITs da api e lint do Helm ficam apenas no deploy.yml. Os ITs do valuation-service não rodam em workflow nenhum.  
Correção: A mesma história que suspende o deploy move essas verificações para o build.yml.

**13. Alerta ao time não sai em produção** (AD-24; Técnica; ação: Autofix)  
values.yaml fixa WHATSAPP_PROVIDER=mock, e o mock devolve sucesso.  
Correção: Exigir provider real em produção na história de higiene.

## Destaques entre médios e baixos (31 médios, 21 baixos, com sobreposições)

- Migração iOS para SPM: justificativa forte demais e falta o passo que a ativa (técnica)
- Piso do broker ≥ 4.3.1 aponta para release arquivada; já apontado antes (técnica)
- Changelogs do livro sem teste em MySQL 8.4; já apontado antes (técnica)
- COTAHIST: coleta resolvida, direito de uso não; já apontado antes (técnica)
- A espinha (~76 KB) virou especificação de implementação em vez de contrato enxuto (rubrica)
- Contrato REST das features novas sem convenção; destino das tabelas do Cerrado; regra de duplicata aproximada da FR-1.14 (rubrica)
