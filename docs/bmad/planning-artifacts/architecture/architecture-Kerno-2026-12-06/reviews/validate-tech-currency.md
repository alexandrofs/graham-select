# Revisão — atualidade tecnológica (tech currency)

- **Alvo:** `ARCHITECTURE-SPINE.md` (Kerno — Gestão Operacional de Carteiras, brownfield)
- **Data:** 2026-12-06
- **Lente:** toda decisão comprometida foi checada contra a web e o projeto real, ou foi afirmada de memória?
- **Método:** cada tecnologia, versão e serviço externo citado na spine foi conferido contra `backend/pom.xml` e os poms dos módulos, o BOM `spring-boot-dependencies-4.2.0` no `~/.m2`, `frontend/pubspec.yaml` e `pubspec.lock`, `helm/kafka`, `docker-compose.yml` e `.github/workflows/deploy.yml`, e depois contra fontes vivas (Maven Central, pub.dev, Docker Hub, kafka.apache.org, releases do Flutter, Oracle, B3, brapi.dev). As entradas `version` do `.memlog.md` mostram que houve pesquisa real (firebase, Kafka, HeatWave, ShedLock), mas incompleta em pontos decisivos.

## Veredito

A maior parte da stack foi checada de verdade e está correta. Uma decisão comprometida, porém, quebra o build: `firebase_messaging` 17.1.0 e `firebase_auth` 7.1.0 exigem Dart 3.12, assim como o `firebase_core` 5.2 que a spine excluiu. Além disso, duas fontes de dados externas (COTAHIST e Brapi) foram assumidas sem conferir termos de uso, plano e cobertura.

## Tabela de tecnologias

| Tecnologia | Versão na spine | Versão no projeto | Estado na web (fonte) | Status |
| --- | --- | --- | --- | --- |
| Java | 25 | 25 (`backend/pom.xml`, `deploy.yml`) | LTS, suportado pelo Spring Boot 4.2 | ok |
| Spring Boot | 4.2.0 | 4.2.0 (parent) | 4.2.0 GA em 2026-11-19 (spring.io: RC1 em 23/10; GA corroborado; BOM presente no `~/.m2`) | ok |
| kafka-clients / spring-kafka | 4.4.0 | 4.4.0 / 4.2.0 (BOM do Boot 4.2.0) | 4.4.0 é a linha mais nova (kafka.apache.org/community/downloads) | ok |
| Apache Kafka (broker) | 4.x "≥ 4.3.1"; hoje 3.7.0 | `apache/kafka:3.7.0` (`helm/kafka/values.yaml`, `docker-compose.yml`) | Suportadas: 4.4.0 (22/10/2026), 4.3.2 (23/10/2026), 4.2.2 (29/09/2026); 3.7 arquivada. Tag `latest` no Docker Hub parada em 4.3.1 (Docker Hub, apache/kafka) | desatualizado (piso 4.3.1 já superado) |
| Helm chart Kafka (KRaft + PVC) | "Kafka 4.x + PVC (helm/kafka)" | Chart próprio, `Deployment` 1 réplica, KRaft, `persistence.enabled: false`, sem template de PVC | — (realidade do projeto) | conflito (PVC não existe no chart) |
| MySQL (servidor) | 8.0 (8.4 em Deferred, antes de abr/2027) | `mysql:8.0` (compose); Testcontainers `mysql:8.0.28` | HeatWave: 8.0 estendido até abr/2027; instâncias 8.0 auto-atualizadas para 8.0.46 em jun/2026; **não se criam novas instâncias 8.0 e restaurar backup gera 8.4** (blogs.oracle.com/mysql, "extending mysql 8.0 support in mysql heatwave") | ok com ressalva |
| mysql-connector-j | "subir 8.2.0" junto com o 8.4 | 8.2.0 fixado em `backend/pom.xml`, **sobrescrevendo** o 26.10.0 gerenciado pelo Boot 4.2 | Última versão 26.10.0 (Maven Central, 20/10/2026), recomendada para servidor 8.0+ (dev.mysql.com) | desatualizado |
| Liquibase | não citado | 5.0.4 (BOM Boot) | — | não verificável (fora do escopo da spine) |
| ShedLock (`shedlock-spring`) | 7.12.0 | 7.12.0 (`backend/api/pom.xml`) | 7.12.0 é a última (Maven Central, 27/11/2026) | ok |
| `shedlock-provider-jdbc-template` | alinhar com 7.12.0 | 5.13.0; `~/.m2` tem `shedlock-core` 5.13.0 **e** 7.12.0 | 7.12.0 publicado em 27/11/2026 (Maven Central) | conflito (já sinalizado pela spine) |
| Flutter / Dart | 3.41.1 / ^3.11.0 | 3.41.1 (`deploy.yml`), `sdk: ^3.11.0` | Estável atual: **3.50.2 / Dart 3.14.2** (04/12/2026); Dart 3.12 saiu em mai/2026 (storage.googleapis.com/flutter_infra_release/releases) | desatualizado (adiado de propósito) |
| `firebase_messaging` | 17.1.0 | ausente | 17.1.0 exige **Dart 3.12**; 17.0.1 exige Dart 3.6 e `firebase_core ^5.1.0` (pub.dev/packages/firebase_messaging/versions) | conflito |
| `firebase_core` | ^5.1 (< 5.2) | `^3.11.0` (lock 3.15.2) | 5.2.0 exige Dart 3.12; 5.1.0 exige Dart 3.6 (pub.dev) | ok (precisa ser fixado `>=5.1.0 <5.2.0`) |
| `firebase_auth` | 7.1.0 | `^5.4.4` (lock 5.7.0) | 7.1.0 exige **Dart 3.12**; 7.0.1 exige Dart 3.6 (pub.dev/packages/firebase_auth/versions) | conflito |
| `firebase-admin` (Java) | 9.12.0 | ausente | 9.12.0 é a última (Maven Central, 12/11/2026); importa `libraries-bom` 26.93.0 e netty 4.2.20 | ok (atenção a conflitos de BOM) |
| FCM HTTP v1 / APNs | FCM HTTP v1 | — | HTTP v1 é a API vigente; API legada desligada | ok |
| Testcontainers | MySQL + Kafka no CI | 2.0.5 (BOM); só `testcontainers-mysql`; CI roda apenas ITs do `api` (H2) | Módulo `testcontainers-kafka` existe na 2.x | conflito (Kafka e CI ausentes) |
| Brapi | cotação corrente + agenda (com CVM) | `https://brapi.dev/api/quote/...?dividends=true` (v1) | Gratuito sem proventos e com 3 meses de histórico; proventos >10 anos só no Pro (R$ 139,99/mês); v2 (`/api/v2/stocks/...`) recomendada para integrações novas; desdobramento/grupamento não constam (brapi.dev/pricing.md, brapi.dev/llms.txt, 30/11/2026) | não verificável (plano e cobertura de eventos) |
| COTAHIST B3 | backfill assíncrono automático | inexistente | Série desde 1986, zip com txt de largura fixa e layout `SeriesHistoricas_Layout.pdf` (rev. 02, 2020); a página declara **"é expressamente vedada a coleta automatizada"**; a página de dados públicos foi descontinuada em 31/03/2026 (Comunicado 001/2026-VTEC) (b3.com.br) | conflito (termos de uso) |
| Exportação Kinvo ("Extrato Carteira" xlsx) | parser no `api` | sem fixture no repositório | Sem documentação pública do formato; relatos de jul/2026 de integrações instáveis (reclameaqui) | não verificável |
| `WhatsappGatewayPort` (TeamAlertPort) | existente | existe (`common/notifications`, `MetaCloudWhatsappGatewayAdapter`) | — | ok |
| CVM (crawler) | fonte prevalente | existente (`SyncCorporateEventsUseCase`) | não reverificado | não verificável |

## Achados

### 1. `firebase_messaging` 17.1.0 e `firebase_auth` 7.1.0 não resolvem com Dart 3.11 — **crítico**

- **Evidência:** no pub.dev, `firebase_messaging` 17.1.0 e `firebase_auth` 7.1.0 têm min Dart **3.12**, o mesmo motivo pelo qual a spine excluiu o `firebase_core` 5.2. O projeto roda com Flutter 3.41.1 (Dart 3.11), conforme `deploy.yml` e `pubspec.yaml`. A memlog (linha 64) checou o limite de Dart só no `firebase_core`. Com essas versões, `flutter pub get` falha.
- **Correção:** na tabela Stack, usar `firebase_messaging` **17.0.1**, `firebase_core` **>=5.1.0 <5.2.0** e `firebase_auth` **7.0.1** (todos com min Dart 3.6; o 17.0.1 depende de `firebase_core ^5.1.0`). Registrar que 17.1.0 / 7.1.0 / 5.2.0 entram junto com o upgrade de toolchain do Deferred.
- **Disposição:** autofix.

### 2. COTAHIST: os termos da B3 proíbem a coleta automatizada que a AD-19 assume — **alto**

- **Evidência:** a página oficial de cotações históricas diz que os dados são propriedade da B3, destinados à consulta, e que "é expressamente vedada a coleta automatizada". A AD-19 fixa "backfill assíncrono das lacunas" a partir do COTAHIST, sem licença nem processo manual. Além disso, o acesso aos dados públicos mudou (descontinuação em 31/03/2026, migração para o Boletim Diário) e o layout oficial mais recente é de 2020. Nada disso aparece na spine nem na memlog.
- **Correção:** escolher e registrar o caminho. Opções: (a) licenciar market data com a B3; (b) carga manual pelo admin, com upload dos zips baixados à mão e parser lendo o arquivo, sem coleta automatizada; (c) histórico via Brapi Pro (mais de 10 anos), aceitando o custo e confirmando se o preço é bruto ou ajustado, já que a AD-19 depende do bruto. Em qualquer caso, fixar a revisão do layout e incluir uma amostra real como fixture de teste.
- **Disposição:** discutir (decisão de produto/jurídica, owner Alex).

### 3. Brapi: plano, endpoint e cobertura de eventos corporativos não confirmados — **alto**

- **Evidência:** no `brapi.dev/pricing.md` (30/11/2026), o plano gratuito não inclui proventos e o Startup cobre só 1 ano. A AD-17 usa a Brapi como segunda fonte da agenda, estendida a GRUPAMENTO, AMORTIZACAO e RESTITUICAO_CAPITAL, e prevê alerta por divergência CVM × Brapi. A página de preços e o `llms.txt` não mencionam desdobramento, grupamento nem bonificação. O adapter atual usa a rota v1 `/api/quote/{t}?dividends=true`, e a brapi recomenda `/api/v2/...` para integrações novas, com janela de compatibilidade para as rotas legadas (aviso por cabeçalhos `Deprecation`/`Sunset`).
- **Correção:** registrar na spine o plano Brapi exigido (e o secret correspondente), o endpoint v2 a usar (`/api/v2/stocks/dividends`) e quais tipos de evento a Brapi realmente entrega. Se não houver grupamento/amortização, a comparação CVM × Brapi da AD-14 vale só para proventos. Adicionar um alerta quando a resposta trouxer o cabeçalho `Sunset`.
- **Disposição:** discutir.

### 4. Alvo do broker Kafka desatualizado: "≥ 4.3.1" — **médio**

- **Evidência:** em kafka.apache.org, as linhas suportadas são 4.4.0, 4.3.2 e 4.2.2; a 4.1 não aparece mais, ao contrário do que diz a memlog (linhas 64 e 66). A tag `latest` do `apache/kafka` no Docker Hub ainda aponta para 4.3.1 (jun/2026). O build já usa `kafka-clients` 4.4.0.
- **Correção:** fixar `apache/kafka:4.4.0`, alinhado ao cliente, em `helm/kafka/values.yaml` e `docker-compose.yml`, e proibir a tag `latest`. O upgrade a partir de 3.7 já em KRaft é suportado; com `emptyDir`, na prática é uma instalação nova.
- **Disposição:** autofix.

### 5. O chart `helm/kafka` não tem PVC: o "Kafka 4.x + PVC" é trabalho novo, não ajuste de valor — **médio**

- **Evidência:** `helm/kafka/templates/` só tem `deployment.yaml` e `service.yaml`, com `persistence.enabled: false` e comentário "emptyDir ou PVC configurável", mas sem template de PVC. O diagrama da spine lê como se o chart já suportasse PVC.
- **Correção:** declarar na AD-24 que o chart ganha template de PVC (ou `StatefulSet` com `volumeClaimTemplates`), `storageClassName` da OCI, e um Job ou script de criação explícita de tópicos, todos espelhados no `deploy.yml`.
- **Disposição:** autofix (texto da AD-24).

### 6. O E2E com Testcontainers (MySQL + Kafka) no CI não existe, e a imagem MySQL de teste difere da produção — **médio**

- **Evidência:** os poms têm só `testcontainers-mysql`, sem `testcontainers-kafka`. O `deploy.yml` roda `mvn clean test` e `-Dtest=*IT` apenas em `-pl api` (H2); os ITs do `valuation-service` não rodam no CI. `BaseRepositoryIT` usa `mysql:8.0.28`, enquanto o HeatWave está em 8.0.46 desde jun/2026 e vai para 8.4. A AD-14 exige que as chaves VIRTUAL com índice único sejam testadas em MySQL real.
- **Correção:** fixar `mysql:8.0.46` nos Testcontainers (e de preferência rodar também em `mysql:8.4`), adicionar `testcontainers-kafka` (2.0.5 via BOM) com `apache/kafka:4.4.0` e incluir no `deploy.yml` um passo com Docker para os ITs do `valuation-service`.
- **Disposição:** autofix (registrar na AD-24 como pré-requisito).

### 7. MySQL 8.0 no HeatWave: o caminho de recuperação já cai em 8.4 — **médio**

- **Evidência:** segundo a Oracle, durante a extensão até abr/2027 não se cria instância 8.0 e restaurar um backup gera uma instância 8.4. Ou seja, um restore de emergência durante este ciclo já roda em 8.4, com as novas migrations (colunas geradas, índices únicos) nunca testadas nessa versão.
- **Correção:** manter o upgrade em Deferred, mas exigir já neste ciclo que os changelogs novos sejam validados em 8.4 (ver achado 6) e registrar o fato na linha do Deferred.
- **Disposição:** discutir.

### 8. `mysql-connector-j` 8.2.0 sobrescreve o 26.10.0 do Boot e não depende do servidor — **médio**

- **Evidência:** `backend/pom.xml` fixa `mysql-connector-java.version` 8.2.0 (2023) em `dependencyManagement`, rebaixando o 26.10.0 gerenciado pelo Boot 4.2. O Connector/J 26.10.0 é recomendado para servidor 8.0+ (dev.mysql.com). O Deferred atrela o bump ao 8.4 ("junto, subir mysql-connector-j 8.2.0"), mas esse vínculo não existe.
- **Correção:** remover o override e deixar o Boot gerenciar. Tirar o conector da linha do Deferred e tratá-lo como higiene de dependência (fora do commit de história, conforme o AGENTS.md).
- **Disposição:** autofix.

### 9. Desalinhamento do ShedLock deve ser pré-condição, não nota de Stack — **médio**

- **Evidência:** `shedlock-spring` 7.12.0 com `shedlock-provider-jdbc-template` 5.13.0. O `~/.m2` tem `shedlock-core` 5.13.0 e 7.12.0, ou seja, o Maven escolhe um deles por proximidade. As AD-13, AD-17 e AD-20 adicionam três agendadores críticos sobre o ShedLock. O provider 7.12.0 existe (Maven Central, 27/11/2026).
- **Correção:** a spine já manda alinhar. Torná-lo pré-requisito explícito da primeira história com agendador novo, com `dependency:tree` sem `shedlock-core` duplicado.
- **Disposição:** autofix.

### 10. Toolchain Flutter com três minors de atraso — **baixo**

- **Evidência:** o estável atual é Flutter 3.50.2 / Dart 3.14.2 (04/12/2026); o projeto está em 3.41.1. A spine adia de propósito, e isso obriga a ficar em majors firebase defasadas (achado 1).
- **Correção:** dar prazo ao item do Deferred (por exemplo, antes do lançamento público ou da próxima exigência de SDK das lojas) e registrar que destrava `firebase_*` 17.1 / 5.2 / 7.1.
- **Disposição:** adiar.

### 11. `firebase_auth` sobe duas majors (5.x → 7.x) e `firebase_core` três (3.x → 5.x) dentro de F8 — **baixo**

- **Evidência:** lock atual com `firebase_core` 3.15.2 e `firebase_auth` 5.7.0. O bump é exigido pelo `firebase_messaging` 17, mas mexe no login do app. Os breaking changes (APIs, iOS/Android mínimos) não foram conferidos na memlog.
- **Correção:** fatiar o bump firebase numa história própria, com teste do fluxo de login antes do push.
- **Disposição:** discutir.

### 12. `firebase-admin` 9.12.0 traz `libraries-bom` 26.93.0 e netty 4.2.20; o projeto fixa `google-auth-library` 1.58.0 — **baixo**

- **Evidência:** POM do `firebase-admin` 9.12.0 no Maven Central; `backend/pom.xml` fixa `google-auth-library.version` 1.58.0 em `dependencyManagement`, o que se sobrepõe ao transitivo, e o Boot também gerencia netty.
- **Correção:** ao adicionar a dependência, conferir `mvn dependency:tree -pl api` e ajustar ou remover o pin de `google-auth-library`, se divergir.
- **Disposição:** autofix (nota na história de F8).

### 13. O formato da exportação Kinvo não pode ser verificado publicamente — **baixo**

- **Evidência:** não há documentação pública do "Extrato Carteira". O PRD descreve particularidades do arquivo (cabeçalho com acentos corrompidos), mas o repositório não tem fixture. Há relatos recentes de instabilidade na Kinvo.
- **Correção:** versionar uma amostra anonimizada como fixture do parser e registrar a data da amostra. O parser deve falhar com erro explícito se o cabeçalho mudar.
- **Disposição:** discutir.

## Itens confirmados sem ressalva

Java 25; Spring Boot 4.2.0 (BOM: kafka 4.4.0, spring-kafka 4.2.0, Testcontainers 2.0.5, Liquibase 5.0.4); `shedlock-spring` 7.12.0; `firebase-admin` 9.12.0; FCM HTTP v1; prazo do HeatWave 8.0 (abr/2027); `WhatsappGatewayPort` existente.

## Contagem

| Severidade | Qtde |
| --- | --- |
| crítico | 1 |
| alto | 2 |
| médio | 6 |
| baixo | 4 |
