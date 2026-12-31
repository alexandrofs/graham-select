---
review: tech-currency
target: docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/ARCHITECTURE-SPINE.md
lens: toda decisão de tecnologia comprometida foi pesquisada na web ou checada contra a realidade, e não afirmada a partir de memória?
date: 2026-12-06
verdict: REVISAR ANTES DE CONGELAR
---

# Review — Atualidade tecnológica da spine Kerno (Gestão Operacional de Carteiras)

## Veredito

**Revisar antes de congelar.** A spine acerta a maior parte das versões *do repositório*, mas a `.memlog.md` mostra que só duas decisões foram de fato pesquisadas na web (`firebase_messaging` e `firebase-admin`). As demais foram "adotadas da realidade" (`(version) Adotados da realidade: Java 25, Spring Boot 4.2.0, Flutter 3.41.1/Dart ^3.11, MySQL 8.0, Kafka 3.7.0, ShedLock 7.12.0`). Isso confirma que essas versões estão no código, mas não que ainda têm suporte nem que cabem no que a spine pede. A checagem encontrou:

- uma versão "verificada" que já está defasada (`firebase_messaging` 16.4.3);
- um broker sem suporte comprometido sem ressalva (Kafka 3.7.0);
- uma premissa de fonte de dados não verificada que afeta o TWR (cotações históricas da Brapi);
- um desalinhamento de artefatos ShedLock dentro do próprio repo;
- detalhes de implementação da coluna gerada com índice único que a spine não fixa.

## Tabela de verificação

| Item da spine | Repo (evidência) | Web (estado em 2026-12-06) | Status |
| --- | --- | --- | --- |
| Java 25 | `backend/pom.xml` `<java.version>25` | LTS. As bibliotecas Google Cloud Java são testadas em Java 25 ([Google Cloud][gc-java]) | OK |
| Spring Boot 4.2.0 | `backend/pom.xml` parent 4.2.0 | GA em 2026-11-19 ([spring.io][sb42]). O suporte OSS vai até 2027-12-31 segundo fonte de terceiros ([endoflife.ai][sb-eol]) | OK |
| MySQL 8.0 | `docker-compose.yml` `mysql:8.0`. Produção usa OCI MySQL Database Service (`helm/graham-select/values.yaml:126`) | EOL comunitário em abr/2026 com 8.0.46. No HeatWave, o suporte foi estendido até abr/2027 e depois vem upgrade automático para 8.4 ([Oracle][oci-ver], [Oracle blog][hw-ext], [OCI release note][hw-rn]) | Ressalva (F6) |
| Apache Kafka 3.7.0 | `docker-compose.yml` e `helm/kafka/values.yaml` com `apache/kafka:3.7.0`. O cliente resolvido é `kafka-clients` **4.4.0** (via Spring Boot 4.2 / spring-kafka 4.2.0, `mvn dependency:tree`) | **3.7 sem suporte desde 2026-07-26**, último patch 3.7.2. Os ciclos suportados são 4.1, 4.2, 4.3 e 4.4 ([endoflife.date][kafka-eol]) | **Defasado** (F2) |
| ShedLock 7.12.0 | `shedlock-spring` 7.12.0, mas `shedlock-provider-jdbc-template` **5.13.0** (`backend/api/pom.xml:206-214`) | 7.12.0 é a última versão (2026-11-23) ([Maven Central][shed-mc], [RELEASES.md][shed-rel]) | **Inconsistente no repo** (F5) |
| Flutter 3.41.1 / Dart ^3.11 | `deploy.yml` / `pubspec.yaml` | Stable atual é 3.50 (2026-11-11). Depois da 3.41 vieram 3.44 e 3.47. O último patch da 3.41 é 3.41.9 com Dart 3.11.5 ([Flutter docs][flutter-new], [issoh][flutter-341]) | Defasado (F7) |
| firebase_messaging 16.4.3 (exige firebase_core 4.x) | App: `firebase_core ^3.11.0`, `firebase_auth ^5.4.4` | **Última versão: 17.1.0** (há ~20 dias), com `firebase_core ^5.1.0`. A 16.4.3 tem ~4 meses. `firebase_auth` está em 7.1.0 (`firebase_core ^5.1.0`). `firebase_core` 5.2.0 exige Dart ≥ 3.12 ([pub.dev versions][fm-ver], [fm 17.1.0][fm-171], [firebase_core][fc-ver], [firebase_auth][fa]) | **Defasado** (F1) |
| firebase-admin (Java) 9.12.0 | Ainda não está no pom. O parent fixa `google-auth-library-oauth2-http` 1.58.0 | 9.12.0 é a última no Maven Central ([Maven Central][fa-mc], [release notes][fa-rn]). O POM compila com target 1.8 e usa `libraries-bom` 26.93.0 ([POM][fa-pom]). Java 25 não aparece explicitamente na documentação do Firebase | OK, com nota (F8) |
| Coluna gerada + índice único como chave de evento (AD-14) | Sem precedente no repo. Liquibase de teste desligado (`application-test.yml`), H2 | Índice `UNIQUE` sobre coluna gerada `VIRTUAL` é suportado no InnoDB ([MySQL 8.0][my-sec]). `UNIQUE` aceita vários `NULL` ([bug 8173][my-null]). Há restrições de FK para colunas `STORED` ([MySQL 8.4][my-gen]) | Viável, com armadilhas (F4) |
| Cotações históricas Brapi (AD-19) | Token em `brapi.token`. Hoje o uso é para cotação corrente (`SyncMarketDataUseCase`) | Profundidade do histórico por plano: Gratuito 3 meses, Startup 1 ano, Pro/Business completo ([FAQ limites][brapi-lim]). Existem `startDate`/`endDate`. `adjustedClose` já embute proventos e desdobramentos. Campos `raw*` com `includeRaw=true` só no Pro ([docs histórico][brapi-hist]) | **Não verificado / risco de encaixe** (F3) |

## Achados

### F1 — ALTO — `firebase_messaging` 16.4.3 / `firebase_core` 4.x está uma major atrás no dia da spine

- A memlog registra "firebase_messaging 16.4.3 (pub.dev, verificado 2026-12-06)". No pub.dev, porém, a sequência mais recente é 17.0.0, 17.0.1 e **17.1.0** (esta de ~20 dias atrás). A 16.4.3 saiu há ~4 meses ([versions][fm-ver]).
- A 17.1.0 depende de `firebase_core ^5.1.0` ([fm 17.1.0][fm-171]). `firebase_auth`, que o app já usa, está em **7.1.0**, também com `firebase_core ^5.1.0` ([firebase_auth][fa]).
- Fixar `firebase_messaging` 16.x/`firebase_core` 4.x faria o app migrar `firebase_core` 3 → 4 e, pouco depois, 4 → 5. Seriam dois bumps major coordenados com `firebase_auth` (5 → 6 → 7) e `google_sign_in`.
- As restrições da 17.x precisam entrar no plano:
  - Firebase iOS SDK 13.0.0;
  - Firebase Android BoM 35 com **minSdk 24**;
  - macOS 11 para Swift Package Manager ([changelog][fm-cl]).
- `firebase_core` 5.2.0 exige **Dart ≥ 3.12**, mas Flutter 3.41.x traz Dart 3.11 ([firebase_core versions][fc-ver]). Para pegar o 5.2.x, o toolchain precisa subir (ver F7). Sem isso, a versão fica limitada a `firebase_core` 5.1.x.
- **Correção sugerida:** trocar a linha da Stack por algo como "firebase_messaging 17.x + firebase_core 5.x + firebase_auth 7.x (bump conjunto; minSdk 24; exige Flutter com Dart ≥ 3.12 para core 5.2+)". Corrigir também a entrada `(version)` da memlog.

### F2 — ALTO — Kafka 3.7.0 está sem suporte e a spine o adota sem ressalva

- O ciclo 3.7 (fev/2024) teve o suporte encerrado em **2026-07-26**, e o último patch é 3.7.2 (dez/2024). Os ciclos suportados hoje são 4.1 a 4.4 ([endoflife.date][kafka-eol]). Fornecedores gerenciados aposentam 3.7 em out/2026 ([Heroku][heroku]).
- A spine faz do Kafka o eixo do núcleo novo (AD-10/12/13: tópicos `ledger`, `market-events`, `portfolio`). Mesmo assim, ela fixa 3.7.0 na Stack e no diagrama de deploy ("Kafka 3.7 (helm/kafka)"). Ao contrário do MySQL, o tema não aparece em Deferred.
- O cliente efetivo já é `kafka-clients` 4.4.0, puxado pelo Spring Boot 4.2. Clientes 4.x mantêm protocolo com brokers ≥ 2.1 (KIP-896) ([anúncio 4.0][kafka40], [compatibilidade 4.4][kafka-compat]). O par funciona, mas é cliente novo contra broker sem suporte.
- O repo já roda em KRaft (`KAFKA_PROCESS_ROLES: broker,controller`), o que remove o principal obstáculo para ir à 4.x.
- **Correção sugerida:** adotar Kafka 4.x (por exemplo, a mesma linha 4.4 do cliente) em `docker-compose.yml` e `helm/kafka/values.yaml` antes das histórias do livro. Se isso não for viável neste ciclo, registrar em Deferred com prazo, como foi feito com o MySQL.

### F3 — ALTO — AD-19 (cotações históricas Brapi) assume uma fonte cujo plano e semântica de preço não foram verificados

- **Profundidade do histórico:**
  - por plano: Gratuito 3 meses, Startup 1 ano, Pro/Business completo ([FAQ][brapi-lim]);
  - a importação Kinvo (F1) traz históricos de vários anos, e TWR e cota (F7) precisam de fechamento diário desde o primeiro lançamento;
  - abaixo do plano Pro, o backfill de lacunas não consegue cobrir o histórico importado. Em vez de "sem cotação" pontual, haveria anos inteiros com o último preço conhecido.
- **Preço ajustado vs. bruto:**
  - o `adjustedClose` da Brapi já embute proventos, desdobramentos e grupamentos ([docs][brapi-hist]);
  - o motor da spine aplica proventos e eventos corporativos explicitamente a partir do livro (AD-10/14). Usar preço ajustado causaria **dupla contagem** de provento e de split no TWR;
  - os campos brutos (`rawClose`) exigem `includeRaw=true`, que é **exclusivo do plano Pro**, e "podem ser nulos";
  - a doc também avisa que `close` pode vir sem ajuste em alguns pontos, então a semântica não é estável.
- **Cota de requisições:** a cota mensal e o limite de tickers por chamada variam por plano. As fontes divergem para o plano gratuito (1.000 vs. 15.000/mês) ([FAQ limites][brapi-lim], [FAQ gratuito][brapi-free]). Os códigos de limite também divergem entre páginas (402 vs. 429) ([docs ações][brapi-acoes]).
- **Ponto positivo:** `startDate`/`endDate` existem, o que viabiliza o backfill por lacuna da AD-19.
- **Correção sugerida:** acrescentar à AD-19:
  - qual campo de preço é persistido (bruto, não ajustado);
  - o plano Brapi mínimo exigido (Pro) como pré-condição, com o custo;
  - o tratamento de 402/429 no backfill.
- Alternativa: registrar como questão aberta uma fonte histórica alternativa ou complementar (por exemplo, a série histórica oficial da B3) para preços brutos.

### F4 — MÉDIO — Coluna gerada + índice único (AD-14): mecanismo válido, mas com armadilhas que a spine precisa fixar

Confirmado:

- o InnoDB aceita índice secundário `UNIQUE` sobre colunas geradas **VIRTUAL**, e os valores são materializados no índice ([MySQL 8.0][my-sec]);
- `UNIQUE` permite vários `NULL`, então "nula para `MANUAL`" funciona como exclusão ([bug 8173 / manual][my-null]).

Armadilhas não endereçadas:

1. **NULL em qualquer componente desliga a unicidade em silêncio.** Se a expressão for `CONCAT(...)` ou similar e algum componente for nulo, a chave vira `NULL` e a linha escapa da unicidade. Um exemplo é `ex_date` ausente num `IMPORTADO` vindo do Kinvo. A expressão precisa ser `CASE WHEN origin='MANUAL' THEN NULL ELSE ... END`, com componentes `NOT NULL` garantidos ou `COALESCE` explícito.
2. **`STORED` × FK em cascata.** Colunas-base de uma coluna gerada `STORED` não podem ter FK com `ON DELETE/UPDATE CASCADE | SET NULL` ([MySQL 8.4][my-gen]). O repo usa `onDelete: CASCADE` com frequência (changelogs 30, 31, 33, 39, 41), e `wallet_id`/`profile_id` entram na chave. A spine deveria fixar **`VIRTUAL`**. Também não se pode criar FK que referencie coluna virtual.
3. **Os testes não exercitam a regra.** `api/src/test/resources/application-test.yml` usa H2 com `liquibase.enabled: false`, então o índice não existe nos `*IT` do `api`. O Liquibase YAML não tem change type para coluna gerada e exige `sql` com `dbms: mysql`, padrão já usado no changelog 28. Esse invariante só será testado com Testcontainers MySQL (hoje só o `valuation-service` usa Testcontainers).
4. **Interação com FR-4.7 e com a trava.** Se `IMPORTADO` e `AUTOMATICO` compartilham a chave, a substituição da FR-4.7 precisa de delete e insert na mesma transação. Já um `IMPORTADO` novo contra um `AUTOMATICO` travado com a mesma chave falha com violação de constraint, e a importação precisa tratar essa colisão como "possível duplicata", não como erro 500.

### F5 — MÉDIO — "ShedLock 7.12.0" é verdade só para metade dos artefatos

- 7.12.0 é a última versão (2026-11-23, [Maven Central][shed-mc]). No repo, porém, `shedlock-spring` e `shedlock-core` estão em 7.12.0, enquanto `shedlock-provider-jdbc-template` ficou em **5.13.0** (`backend/api/pom.xml:211-213`, confirmado por `mvn dependency:tree`).
- A 7.0.0-RC1 mudou contratos entre core e providers SQL ([RELEASES.md][shed-rel]):
  - `DatabaseProduct` foi movido para `net.javacrumbs.shedlock.provider.sql`;
  - os providers passaram a lançar `LockException` em erro inesperado;
  - `withTimezone` foi depreciado em favor de `forceUtcTimeZone`.
- A spine adiciona três jobs novos com ShedLock (varredor da AD-13, `CorporateEventsScheduler` da AD-17 e semanal de push da AD-20).
- **Correção sugerida:** alinhar o provider a 7.12.0 (por exemplo, via `shedlock-bom`) antes das histórias e citar o alinhamento na Stack.

### F6 — MÉDIO — MySQL 8.0: o Deferred está correto, mas o prazo é mais duro do que "antes do lançamento público"

- O EOL comunitário foi em abr/2026 (8.0.46) ([Oracle][oci-ver], [MySQL relnotes][my-rn]).
- Produção roda em OCI MySQL Database Service. Ali o suporte foi estendido até **abr/2027**, com **upgrade automático para 8.4** depois disso ([Oracle blog][hw-ext]). Desde abr/2026 já não é possível criar novos DB systems 8.0 ([OCI release note][hw-rn]), o que afeta a recriação de ambiente e o restore em nova instância.
- O upgrade é irreversível, e a Oracle recomenda backup lógico prévio ([Oracle JP][hw-eol-jp]).
- **Correção sugerida:**
  - registrar no Deferred o prazo duro (abr/2027, upgrade forçado);
  - fixar 8.4 LTS como alvo;
  - validar a coluna gerada/índice (F4) também em 8.4.
- Nota lateral: o parent fixa `mysql-connector-j` **8.2.0** (2023) em `dependencyManagement`, sobrepondo a versão gerida pelo Boot 4.2. Vale revisar junto.

### F7 — BAIXO — Flutter 3.41.1 está três releases estáveis atrás

- O stable atual é **3.50** (2026-11-11), e antes vieram 3.44 (mai) e 3.47 (ago) ([Flutter docs][flutter-new]).
- O app não está sequer no último patch da 3.41 (3.41.9 / Dart 3.11.5) ([issoh][flutter-341]).
- Isso passa a importar por causa da F1: `firebase_core` 5.2+ exige Dart ≥ 3.12. Além disso, a `firebase_messaging` 17.1.0 migra para "built-in Kotlin on Flutter 3.44" ([changelog][fm-cl]).
- **Correção sugerida:** registrar o bump de Flutter como pré-requisito da F8 ou fixar `firebase_core` em `<5.2`.

### F8 — BAIXO — firebase-admin Java 9.12.0: confirmado, com duas notas

- 9.12.0 é a última versão no Maven Central ([metadata][fa-mc]) e nas release notes ([Firebase][fa-rn]). A entrada da memlog "confirmar no Maven Central ao pinar" fica resolvida.
- **Java 25:** a documentação do SDK cita Java 8+ e recomenda 11/17. O POM compila com target 1.8 ([POM][fa-pom]). O suporte a Java 25 é **inferido** (as bibliotecas Google Cloud Java são testadas em 25 ([Google Cloud][gc-java])), não declarado pelo Firebase. Um smoke test de envio FCM em Java 25 na história da F8 cobre o risco.
- **Conflito de dependência:** o firebase-admin depende de `libraries-bom` 26.93.0 para `google-auth-library`, Guava e `google-http-client`. O `backend/pom.xml` fixa `google-auth-library-oauth2-http` **1.58.0** em `dependencyManagement` (a última é 1.59.0, [metadata][gauth-mc]), e esse pin vai sobrepor a versão que o firebase-admin espera. Rodar `mvn dependency:tree` ao adicionar o SDK e alinhar a versão pelo BOM.
- O protocolo FCM HTTP v1 está correto. A API legada foi desligada, mas esse fato não foi reverificado nesta revisão.

## O que está bem fundamentado

- Java 25 e Spring Boot 4.2.0 batem com o repo e têm suporte vigente.
- O MySQL 8.0 foi corretamente sinalizado como EOL e diferido (só falta o prazo, F6).
- A escolha de `firebase-admin` + HTTP v1 por trás de `PushGatewayPort` está correta e isola bem a troca de versão.
- O mecanismo de coluna gerada com índice único é suportado no MySQL 8.0 e 8.4.

## Ações recomendadas (resumo)

1. **Stack:** trocar `firebase_messaging 16.4.3 / firebase_core 4.x` por `17.x / 5.x` (+ `firebase_auth 7.x`) e anotar minSdk 24 e Dart ≥ 3.12 (F1, F7).
2. **Stack/Deferred:** Kafka 3.7.0 → 4.x, ou um Deferred com prazo explícito (F2).
3. **AD-19:** fixar preço bruto (não ajustado), plano Brapi Pro como pré-condição e tratamento de 402/429 (F3).
4. **AD-14:** coluna `VIRTUAL`, expressão `CASE` com componentes não nulos, changelog `sql` com `dbms: mysql` e IT com Testcontainers MySQL (F4).
5. **Repo:** alinhar `shedlock-provider-jdbc-template` a 7.12.0 (F5).
6. **Deferred MySQL:** prazo duro abr/2027 no OCI, alvo 8.4 LTS (F6).
7. **memlog:** corrigir a entrada `(version) firebase_messaging 16.4.3 ... verificado` e acrescentar entradas `(version)` com fonte para Kafka, ShedLock, Flutter e Brapi.

## Fontes

[gc-java]: https://docs.cloud.google.com/java/docs/supported-java-versions
[sb42]: https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/
[sb-eol]: https://endoflife.ai/spring-boot/4.2
[oci-ver]: https://docs.oracle.com/en-us/iaas/mysql-database/doc/mysql-server-versions.html
[hw-ext]: https://blogs.oracle.com/mysql/extending-mysql-8-0-support-in-mysql-heatwave
[hw-rn]: https://docs.oracle.com/iaas/releasenotes/mysql-database/heatwave-970-849-8046.htm
[hw-eol-jp]: https://blogs.oracle.com/mysql-jp/endoflife-of-heatwave-mysql-80-version-jp
[my-rn]: https://dev.mysql.com/doc/relnotes/mysql/8.0/en/index.html
[kafka-eol]: https://endoflife.date/apache-kafka
[heroku]: https://devcenter.heroku.com/changelog-items/3723
[kafka40]: https://kafka.apache.org/blog/2025/03/18/apache-kafka-4.0.0-release-announcement/
[kafka-compat]: https://kafka.apache.org/44/getting-started/compatibility/
[shed-mc]: https://repo1.maven.org/maven2/net/javacrumbs/shedlock/shedlock-provider-jdbc-template/maven-metadata.xml
[shed-rel]: https://github.com/lukas-krecan/ShedLock/blob/master/RELEASES.md
[flutter-new]: https://docs.flutter.dev/release/whats-new
[flutter-341]: https://www.issoh.co.jp/md/tech/12325
[fm-ver]: https://pub.dev/packages/firebase_messaging/versions
[fm-171]: https://pub.dev/packages/firebase_messaging/versions/17.1.0
[fm-cl]: https://pub.dev/packages/firebase_messaging/changelog
[fc-ver]: https://pub.dev/packages/firebase_core/versions
[fa]: https://pub.dev/packages/firebase_auth
[fa-mc]: https://repo1.maven.org/maven2/com/google/firebase/firebase-admin/maven-metadata.xml
[fa-rn]: https://firebase.google.com/support/release-notes/admin/java
[fa-pom]: https://repo1.maven.org/maven2/com/google/firebase/firebase-admin/9.12.0/firebase-admin-9.12.0.pom
[gauth-mc]: https://repo1.maven.org/maven2/com/google/auth/google-auth-library-oauth2-http/maven-metadata.xml
[my-sec]: https://dev.mysql.com/doc/refman/8.0/en/create-table-secondary-indexes.html
[my-gen]: https://dev.mysql.com/doc/refman/8.4/en/create-table-generated-columns.html
[my-null]: https://bugs.mysql.com/bug.php?id=8173
[brapi-lim]: https://brapi.dev/faq/quais-as-limitacoes
[brapi-free]: https://brapi.dev/faq/o-plano-gratuito-tem-limitacoes-importantes
[brapi-hist]: https://brapi.dev/docs/acoes/historico
[brapi-acoes]: https://brapi.dev/docs/acoes

- Java/Google Cloud: <https://docs.cloud.google.com/java/docs/supported-java-versions>
- Spring Boot 4.2.0 GA: <https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/> · suporte: <https://endoflife.ai/spring-boot/4.2>
- MySQL/HeatWave: <https://docs.oracle.com/en-us/iaas/mysql-database/doc/mysql-server-versions.html> · <https://blogs.oracle.com/mysql/extending-mysql-8-0-support-in-mysql-heatwave> · <https://docs.oracle.com/iaas/releasenotes/mysql-database/heatwave-970-849-8046.htm> · <https://dev.mysql.com/doc/relnotes/mysql/8.0/en/index.html>
- MySQL índices/colunas geradas: <https://dev.mysql.com/doc/refman/8.0/en/create-table-secondary-indexes.html> · <https://dev.mysql.com/doc/refman/8.4/en/create-table-generated-columns.html> · <https://bugs.mysql.com/bug.php?id=8173>
- Kafka: <https://endoflife.date/apache-kafka> · <https://kafka.apache.org/blog/2025/03/18/apache-kafka-4.0.0-release-announcement/> · <https://kafka.apache.org/44/getting-started/compatibility/> · <https://devcenter.heroku.com/changelog-items/3723>
- ShedLock: <https://repo1.maven.org/maven2/net/javacrumbs/shedlock/shedlock-provider-jdbc-template/maven-metadata.xml> · <https://github.com/lukas-krecan/ShedLock/blob/master/RELEASES.md>
- Flutter: <https://docs.flutter.dev/release/whats-new> · <https://www.issoh.co.jp/md/tech/12325>
- FlutterFire: <https://pub.dev/packages/firebase_messaging/versions> · <https://pub.dev/packages/firebase_messaging/versions/17.1.0> · <https://pub.dev/packages/firebase_messaging/changelog> · <https://pub.dev/packages/firebase_core/versions> · <https://pub.dev/packages/firebase_auth>
- firebase-admin Java: <https://repo1.maven.org/maven2/com/google/firebase/firebase-admin/maven-metadata.xml> · <https://firebase.google.com/support/release-notes/admin/java> · <https://repo1.maven.org/maven2/com/google/firebase/firebase-admin/9.12.0/firebase-admin-9.12.0.pom> · <https://repo1.maven.org/maven2/com/google/auth/google-auth-library-oauth2-http/maven-metadata.xml>
- Brapi: <https://brapi.dev/faq/quais-as-limitacoes> · <https://brapi.dev/faq/o-plano-gratuito-tem-limitacoes-importantes> · <https://brapi.dev/docs/acoes/historico> · <https://brapi.dev/docs/acoes>
