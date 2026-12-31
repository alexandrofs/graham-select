---
review: tech-currency
target: docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/ARCHITECTURE-SPINE.md
lens: toda decisão comprometida foi pesquisada na web ou checada contra a realidade (versões vigentes, tecnologia ainda existe e serve), e não afirmada de memória?
date: 2026-12-08
spine_updated: 2026-12-07
verdict: APROVAR COM RESSALVAS
---

# Revisão — atualidade tecnológica (passada nova sobre a versão de 2026-12-07)

**Método:** cada tecnologia, versão, serviço e fonte externa citada na spine foi conferida em três lugares:

- **o repositório:** `backend/pom.xml` e poms dos módulos, `frontend/pubspec.yaml` e `pubspec.lock`, `frontend/ios`, `frontend/android`, `helm/kafka`, `helm/graham-select`, `docker-compose.yml`, `.github/workflows/deploy.yml` e os adapters citados;
- **as fontes vivas, em 2026-12-08:** `maven-metadata.xml` do Maven Central, pub.dev, Docker Hub, kafka.apache.org, `releases_macos.json` do Flutter, release notes do Firebase, changelog da Graph API da Meta, brapi.dev, b3.com.br, dados.cvm.gov.br e blogs da Oracle;
- **as entradas `version` da `.memlog.md`** (linhas 33, 34, 48, 64, 66 e 81).

As revisões anteriores em `reviews/` serviram de contexto. Achados já resolvidos na spine não são repetidos.

## Veredito

A tabela **Stack** está correta e foi pesquisada de verdade. Todas as versões fixadas resolvem e são as mais novas compatíveis com Dart 3.11:

- `firebase_messaging` 17.0.1, `firebase_core` >=5.1 <5.2 e `firebase_auth` 7.0.1;
- `firebase-admin` 9.12.0, ShedLock 7.12.0 e Spring Boot 4.2.0;
- `kafka-clients` 4.4.0.

As **integrações externas**, porém, foram assumidas sem conferência. Três delas têm impacto alto:

- O Firebase Apple SDK 13, puxado pelas versões fixadas, abandonou o CocoaPods, e o app iOS é todo CocoaPods.
- O `TeamAlertPort` vai sobre a Graph API v21.0, que expira em 21/01/2027, e envia texto livre, que a Meta recusa fora da janela de 24 h.
- A fonte-alvo da agenda (dados abertos da CVM) não tem, no grupo de companhias, nenhum conjunto estruturado de proventos ou eventos.

Nenhum achado é crítico. Os altos devem entrar como pré-condição ou critério de saída nas histórias afetadas antes do congelamento.

## Tabela de tecnologias

| Tecnologia | Afirmação da spine | Realidade no repo | Realidade na web (2026-12-08) | Status |
| --- | --- | --- | --- | --- |
| Java | 25 | `backend/pom.xml:24`; `deploy.yml:32` (temurin 25) | LTS, suportado pelo Boot 4.2 | ok |
| Spring Boot | 4.2.0 | parent 4.2.0 (`backend/pom.xml:10`) | 4.2.0 é a `release` mais nova no Maven Central (lastUpdated 2026-11-19) | ok |
| kafka-clients | 4.4.0 (via Boot) | BOM do Boot 4.2.0 | 4.4.0 é a linha mais nova (kafka.apache.org/community/downloads) | ok |
| Apache Kafka (broker) | "4.x estável mais recente (≥ 4.3.1; hoje 3.7.0)", KRaft + PVC | `apache/kafka:3.7.0` (`helm/kafka/values.yaml:5`, `docker-compose.yml:19`); `persistence.enabled: false`; só `deployment.yaml` e `service.yaml` | Suportadas: 4.4.0 (22/10/2026), 4.3.2 (23/10), 4.2.2 (29/09). **4.3.1 arquivada.** Tag `latest` do Docker Hub parada em 4.3.1 (24/06/2026). Tag `4.4.0` existe | desatualizado (piso) / conflito (PVC) |
| MySQL | 8.0; 8.4 LTS "obrigatório antes de abr/2027" (Deferred) | `mysql:8.0` (compose); OCI MySQL (`helm/graham-select/values.yaml:126`); Testcontainers `mysql:8.0.28` (`BaseRepositoryIT.java:37`) | HeatWave: 8.0 só com patch de segurança até abr/2027, **sem novas instâncias 8.0**, auto-upgrade para 8.4 depois (blogs.oracle.com) | ok com ressalva |
| mysql-connector-j | "junto, subir `mysql-connector-j` 8.2.0" | override 8.2.0 (`backend/pom.xml:30,84-85`) | 26.10.0 é a última (Maven Central, 20/10/2026) e é gerenciada pelo Boot | desatualizado |
| Liquibase (colunas VIRTUAL + índice único) | AD-14, testado em MySQL real | 5.0.4 via BOM | não reverificado | não verificável |
| ShedLock | 7.12.0; "alinhar provider, hoje 5.13.0" | `shedlock-spring` 7.12.0 e `shedlock-provider-jdbc-template` **5.13.0** (`backend/api/pom.xml:206-214`) | provider 7.12.0 existe (Maven Central, 27/11/2026) | conflito já declarado |
| Testcontainers (MySQL + Kafka no CI) | AD-24: E2E de replay e chaves no CI | só `testcontainers-mysql`; CI roda `-pl api -Dtest=*IT` (H2) (`deploy.yml:39-40`); ITs do `valuation-service` fora do CI | `testcontainers-kafka` 2.0.5 existe | conflito |
| Flutter / Dart | 3.41.1 / ^3.11.0 | `deploy.yml:45`; `pubspec.yaml:22` | Estável 3.50.2 / Dart 3.14.2 (04/12/2026). Dart 3.12 desde Flutter 3.44.0 (18/05/2026). Último patch da 3.41 = 3.41.9 (Dart 3.11.5) | desatualizado (adiado de propósito) |
| `firebase_messaging` | 17.0.1 | ausente | 17.0.1 com min Dart 3.6 e `firebase_core ^5.1.0`; 17.1.0 com Dart 3.12. **17.0.0 sobe Firebase iOS SDK 13 e Android BoM 35 (minSdk 24) e adiciona APIs de FID** (changelog pub.dev) | ok na versão / risco de build iOS |
| `firebase_core` | >=5.1.0 <5.2.0 | `^3.11.0` (lock 3.15.2) | 5.1.0 com Dart 3.6; 5.2.0 com Dart 3.12 | ok |
| `firebase_auth` | 7.0.1 | `^5.4.4` (lock 5.7.0) | 7.0.1 com Dart 3.6 e `firebase_core ^5.1.0`; 7.1.0 com Dart 3.12 | ok |
| Firebase Apple SDK (transitivo) | não citado | iOS em **CocoaPods** (`ios/Podfile`, `Pods/`, 0 refs SwiftPM no `project.pbxproj`); deployment target 15.0 | **13.0.0 (07/10/2026): fim da distribuição por CocoaPods, só SwiftPM e binário; min iOS 15; min Xcode 26.2** (firebase.google.com/support/release-notes/ios) | conflito |
| `firebase-admin` (Java) | 9.12.0, FCM HTTP v1 | ausente; `google-auth-library` fixado em 1.58.0 (`backend/pom.xml:31`) | 9.12.0 é a última (11/11/2026). **9.10.0 (02/07/2026) deprecou `token`/`tokens` em favor de `fid`/`fids`** | ok na versão / modelo de token desatualizado |
| FCM / APNs | `push_device_tokens`; credencial FCM espelhada no Helm | nenhum `google-services.json`, `GoogleService-Info.plist`, `firebase_options.dart` nem entitlement `aps-environment`; `FirebaseOptions` única via `--dart-define` com chaves web (`frontend/lib/main.dart:151-160`) | FCM HTTP v1 vigente; registration token em deprecação para FID, sem data de remoção | não verificável (infra nativa inexistente) |
| Deep link `kerno://` | AD-20 | esquema não registrado em `AndroidManifest.xml` nem em `Info.plist` | — | trabalho novo não declarado |
| WhatsApp (base do `TeamAlertPort`) | "sobre o `WhatsappGatewayPort` existente" | `MetaCloudWhatsappGatewayAdapter` com `graph.facebook.com/v21.0` (`application.yml:85`, `values.yaml:39`, `configmap.yaml:35`); envia `"type": "text"` (`MetaCloudWhatsappGatewayAdapter.java:65`) | **v21.0 expira em 21/01/2027**; atual v26.0. Texto livre fora da janela de 24 h é recusado (erro 131047): mensagem iniciada pela empresa exige template | conflito |
| Brapi | `/api/quote` (cotação, fundamentos, proventos até o spike); alerta em `Sunset` | `baseUrl https://brapi.dev/api` + `/quote/{tickers}` com `modules=summaryProfile,financialData,defaultKeyStatistics` e `token` na query (`BrapiMarketDataAdapter.java:200-203`) | `/api/quote` é v1; a v2 (`/api/v2/...`) é a recomendada. O `llms.txt` não documenta cabeçalhos `Deprecation`/`Sunset`. Token por `Authorization: Bearer`. Proventos a partir do Startup (1 ano); gratuito com 1 ativo/req e 1.000 req/mês. Grupamento e bonificação não nomeados | não verificável (plano não registrado) |
| CVM (fonte-alvo da agenda) | spike numa "fonte CVM real e estruturada (por exemplo, dados.cvm.gov.br)" | `CvmOfficialCrawlerAdapter` busca `https://sistemas.cvm.gov.br/proventos/<ticker>` com jsoup (`CvmOfficialCrawlerAdapter.java:64`) | O grupo "Companhias" de dados.cvm.gov.br tem DFP, ITR, FRE, FCA, IPE (documentos **não estruturados**), Valores Mobiliários Negociados e Recompra. **Nenhum conjunto de proventos por ação nem de desdobramento/grupamento.** FII: informes mensal/trimestral/anual estruturados, sem confirmação de rendimento por cota com data-com | conflito provável |
| COTAHIST B3 | upload manual pelo admin; "zips anuais, mensais e diários"; layout `SeriesHistoricas_Layout.pdf` | inexistente; sem fixture | Página: "é expressamente vedada a coleta automatizada", dados de propriedade da B3 "para consulta informativa". Mostra link para a série completa e um arquivo demo, mas **não lista os zips anuais, mensais e diários**. Revisão do layout não exibida | ok na coleta / licença de uso não verificada |
| Exportação Kinvo (xlsx) | parser no `api` (`fastexcel` em `common/pom.xml:63-68`) | sem fixture; o addendum diz "Mapeamento a validar contra o arquivo real" | sem documentação pública do formato; relatos de instabilidade (reclameaqui) | não verificável |
| SSE / `user-data-purged` broadcast | herdado | existente | — | ok |

## Achados

### TC-1 — O Firebase Apple SDK 13, puxado pelas versões fixadas, não sai mais por CocoaPods, e o app iOS é CocoaPods — **alto**

- **Evidência:**
  - O changelog do `firebase_messaging` 17.0.0 (pub.dev) traz "bump Firebase iOS SDK to 13.0.0" como breaking change. A Stack fixa 17.0.1 com `firebase_core` 5.1.
  - As release notes do Firebase Apple 13.0.0 (07/10/2026, https://firebase.google.com/support/release-notes/ios) dizem que o SDK passa a sair **só** por Swift Package Manager e binário, e que o mínimo é Xcode 26.2.
  - O app usa `frontend/ios/Podfile` (`platform :ios, '15.0'`), `Pods/` e `Podfile.lock`, sem nenhuma referência SwiftPM em `project.pbxproj`.
  - A `.memlog.md` (linhas 64 e 81) conferiu só o limite de Dart, não a cadeia nativa.
- **Correção:**
  - Registrar na linha do Deferred "Upgrade do Firebase no app" a pré-condição: migrar o iOS para SwiftPM (o Flutter tem suporte; confirmar se a 3.41 exige `--enable-swift-package-manager`) e usar Xcode ≥ 26.2 local e no build.
  - O critério de aceite é `flutter build ios` e `flutter build apk` verdes com 17.0.1 / 5.1 / 7.0.1 antes de qualquer código de F8.
  - Confirmar também que `flutter.minSdkVersion` da 3.41 é ≥ 24, porque o BoM 35 do Android exige minSdk 24.

### TC-2 — `TeamAlertPort` sobre a Graph API v21.0 (expira em 21/01/2027) com mensagem de texto livre — **alto**

- **Evidência:**
  - A AD-24 faz do `TeamAlertPort` o **único** caminho de alerta: falha da agenda, cancelamento após pagamento, DLQ, `FAILED` e `Sunset`. Ele roda sobre `MetaCloudWhatsappGatewayAdapter`, com `https://graph.facebook.com/v21.0` em `application.yml:85`, `helm/graham-select/values.yaml:39` e `templates/configmap.yaml:35`.
  - O changelog de versões da Graph API (https://developers.facebook.com/docs/graph-api/changelog/versions) dá a v21.0 como lançada em 02/10/2024 e expirando em **21/01/2027**, cerca de 6 semanas a partir de hoje. A atual é a v26.0.
  - O adapter envia `"type": "text"` (`MetaCloudWhatsappGatewayAdapter.java:65`). Mensagem iniciada pela empresa fora da janela de 24 h é recusada com erro 131047 e exige template aprovado (por exemplo, https://help.wanotifier.com/en/article/fix-error-131047-re-engagement-message-1mlscvt/).
  - Resultado: alertas ao time falham em silêncio, justamente o caso que a AD-17 quer evitar.
- **Correção:**
  - Subir para v25.0 ou v26.0 nos quatro lugares exigidos pelo AGENTS.md (application.yml, values, configmap, deploy.yml).
  - Enviar os alertas por **template de utilidade aprovado**.
  - Fixar na AD-24 que uma falha de envio do `TeamAlertPort` é registrada em `ERROR` e não é engolida.
  - A troca de versão é higiene urgente, fora das histórias de F1–F8.

### TC-3 — A fonte-alvo "CVM real e estruturada" provavelmente não existe para proventos e eventos — **alto**

- **Evidência:**
  - O grupo "Companhias" de https://dados.cvm.gov.br/group/companhias lista DFP, ITR, FRE, FCA, IPE (descrito como documentos **não estruturados**), Valores Mobiliários Negociados e Detidos e Programa de Recompra. Nenhum desses conjuntos traz provento por ação com data-com e data de pagamento, nem desdobramento, grupamento ou bonificação.
  - Para FII (https://dados.cvm.gov.br/group/fundos-de-investimento) há informes estruturados, mas não foi possível confirmar rendimento por cota com data-com.
  - O adapter atual consulta `https://sistemas.cvm.gov.br/proventos/<ticker>` (`CvmOfficialCrawlerAdapter.java:64`), uma rota sem documentação pública. A própria spine admite que não há prova de que funcione.
  - A AD-17 fixa o spike, mas não diz o que acontece se ele **falhar**. Nesse caso a Brapi v1 fica como fonte de agenda por tempo indeterminado, e a Brapi não nomeia grupamento nem bonificação.
- **Correção:**
  - Dar ao spike candidatos explícitos: IPE "Aviso aos Acionistas" (PDF, exige extração), informe mensal estruturado de FII, `/api/v2/stocks/dividends` da Brapi ("eventos em ações", plano Startup ou superior) e dados de eventos corporativos licenciados da B3.
  - Fixar um critério de saída com prazo. Se nenhuma fonte cobrir grupamento e bonificação, eventos corporativos passam a depender do importado ou manual (FR-5.6), com aviso, e isso deve ser registrado como decisão, não como Deferred implícito.

### TC-4 — FCM está migrando de registration token para FID, e a spine modela `push_device_tokens` — **médio**

- **Evidência:**
  - As release notes do Admin Java (https://firebase.google.com/support/release-notes/admin/java) mostram que a 9.10.0 (02/07/2026) deprecou `Message.token`, `MulticastMessage.tokens` e os builders, e adicionou `fid`/`fids`.
  - Pelos guias de migração de fornecedores (https://docs.customer.io/integrations/sdk/flutter/whats-new/fid-migration.md, https://www.moengage.com/docs/user-guide/campaigns-and-channels/mobile-push/notification-features-and-behavior/firebase-installation-id-migration), o `firebase-messaging` Android 25.1.0 deprecou `getToken`/`onNewToken`.
  - O `firebase_messaging` 17.0.0 adiciona "FID registration APIs".
  - Ainda não há data de remoção, mas a spine nasce no modelo deprecado, e o FID só chega ao dispositivo depois que o usuário atualiza o app.
- **Correção:** na AD-20, guardar o identificador do dispositivo com o tipo (`FID` preferido, `TOKEN` como fallback), enviar por `fid`/`fids` e remover pelo mesmo critério de inválido. Usar `sendEach*`, nunca `sendAll`/`sendMulticast`, deprecados desde 9.2.0.

### TC-5 — Infraestrutura nativa de push e deep link não existe no app, e a spine a trata como dada — **médio**

- **Evidência:**
  - Não há `google-services.json`, `GoogleService-Info.plist`, `firebase_options.dart` nem entitlement `aps-environment` no `frontend/` (os únicos `.entitlements` são do macOS).
  - O `Firebase.initializeApp` usa uma única `FirebaseOptions` com chaves web vindas de `--dart-define` (`frontend/lib/main.dart:151-160`), o que não serve para FCM em Android e iOS (precisa de `appId` por plataforma).
  - O esquema `kerno://` da AD-20 não está registrado em `AndroidManifest.xml` nem em `Info.plist`.
  - A AD-BROWNFIELD-4 espelha só a "credencial FCM" e não cita a chave APNs (.p8), que vai no console Firebase.
  - Sobre Android 13+ (`POST_NOTIFICATIONS`) e o pedido de permissão no iOS, a spine não diz nada.
- **Correção:** registrar na AD-20 o trabalho de setup nativo como parte da história de upgrade do Firebase:
  - opções por plataforma (FlutterFire CLI ou `--dart-define` por plataforma);
  - capability Push e chave APNs;
  - registro do esquema `kerno://` (ou App Links / Universal Links);
  - fluxo de permissão;
  - quais segredos vão para `secret.yaml` e `deploy.yml`.

### TC-6 — Piso do broker "≥ 4.3.1" aponta para release arquivada — **médio**

- **Evidência:**
  - Em https://kafka.apache.org/community/downloads/ as linhas suportadas são 4.4.0 (22/10/2026), 4.3.2 e 4.2.2, e a 4.3.1 está arquivada.
  - No Docker Hub, `apache/kafka:4.4.0` foi publicada em 22/10/2026, mas `latest` continua em 4.3.1.
  - A `.memlog.md:66` chama a 4.3.1 de "release 4.x confirmada" e diz que as linhas 4.1–4.4 são suportadas; ambas as afirmações já estão vencidas.
- **Correção:** fixar `apache/kafka:4.4.0` na Stack (alinhado ao `kafka-clients` 4.4.0) em `helm/kafka/values.yaml` e `docker-compose.yml`, e proibir `latest`.

### TC-7 — "Kafka 4.x + PVC (helm/kafka)" pressupõe um chart que não existe — **médio**

- **Evidência:** `helm/kafka/values.yaml` tem `persistence.enabled: false`, e `templates/` só tem `deployment.yaml` e `service.yaml`, sem PVC nem `StatefulSet`. A AD-24 e o diagrama de deploy leem como ajuste de valor, e a criação explícita de tópicos também não tem mecanismo (Job ou script).
- **Correção:** declarar na AD-24 o trabalho novo: `StatefulSet` com `volumeClaimTemplates` ou template de PVC, `storageClassName` da OCI, Job de criação de tópicos com partições e retenção, e validação com `helm lint` e `helm template`.

### TC-8 — O E2E "Testcontainers (MySQL + Kafka) no CI" da AD-24 não existe, e a imagem MySQL de teste está defasada — **médio**

- **Evidência:**
  - Não há `testcontainers-kafka` nos poms. O CI roda `mvn clean test` e `mvn test -pl api -am "-Dtest=*IT"` (`deploy.yml:39-40`), com ITs do `api` em H2; os ITs do `valuation-service` não rodam.
  - `BaseRepositoryIT.java:37` usa `mysql:8.0.28`, enquanto a produção HeatWave está em ≥ 8.0.46 e vai para 8.4.
  - A AD-14 e a AD-21 dependem de MySQL real para colunas VIRTUAL, índice único e locks InnoDB.
- **Correção:** como pré-condição da primeira história do livro, adicionar `testcontainers-kafka` 2.0.5 (BOM), usar `mysql:8.0.46` e `mysql:8.4` nos containers e criar no `deploy.yml` um passo com Docker para os ITs do `valuation-service` e do novo IT de expurgo.

### TC-9 — MySQL HeatWave: o caminho de recuperação já cai em 8.4 durante este ciclo — **médio**

- **Evidência:** pelos blogs da Oracle (https://blogs.oracle.com/mysql/extending-mysql-8-0-support-in-mysql-heatwave e https://docs.oracle.com/en-us/iaas/mysql-database/doc/mysql-server-versions.html), não se criam instâncias 8.0 novas, e as existentes recebem só patches de segurança até abr/2027, com auto-upgrade para 8.4 em seguida. O rollback da AD-24 ("restaurar o backup") e qualquer instância nova sobem em 8.4. A spine adia o 8.4 para "antes de abr/2027", mas os changelogs do livro (colunas geradas, índices únicos, `INSERT … SELECT`) nascem agora sem teste em 8.4.
- **Correção:** manter o upgrade em Deferred, mas exigir já neste ciclo que todos os changelogs novos passem em `mysql:8.4` (TC-8). Registrar que o rollback da release única restaura em 8.4.

### TC-10 — COTAHIST: os termos limitam o uso a "consulta informativa", e a spine trata só a coleta — **médio**

- **Evidência:**
  - A página oficial (https://www.b3.com.br/pt_br/market-data-e-indices/servicos-de-dados/market-data/historico/mercado-a-vista/) afirma a propriedade exclusiva da B3, uso para consulta informativa e veda a coleta automatizada.
  - A AD-19 resolve a coleta (upload manual), mas usa o dado num produto com planos pagos (TWR, cota). A licença de uso, e não só a de coleta, não foi conferida, e o Deferred fala só em "coleta automatizada do histórico".
  - A página hoje não lista os zips anuais, mensais e diários que a spine cita, só o link da série e um demo, e não mostra a revisão do layout.
- **Correção:** acrescentar ao item do Deferred "Licença de market data da B3" a dúvida sobre uso comercial do histórico (owner Alex, jurídico). Registrar a data e a revisão do layout da amostra usada como fixture e confirmar a disponibilidade dos arquivos por período antes da história.

### TC-11 — Brapi: rota v1, plano não registrado, `Sunset` não documentado e token na query — **médio**

- **Evidência:**
  - O `llms.txt` (https://brapi.dev/llms.txt) chama `/api/quote/{tickers}` de endpoint v1, recomenda `/api/v2/...` e mapeia a migração.
  - Não documenta cabeçalhos `Deprecation`/`Sunset`, que são o único gatilho de alerta da AD-19.
  - Recomenda `Authorization: Bearer`, mas o adapter manda `token` na query (`BrapiMarketDataAdapter.java:202`), que vaza em logs de proxy.
  - O pricing (https://brapi.dev/pricing) mostra que o gratuito não especifica proventos e permite 1 ativo por requisição e 1.000 req/mês, enquanto o Startup traz proventos com 1 ano. A spine depende da Brapi para fundamentos e proventos sem registrar o plano.
  - A `.memlog.md` registrou a v2 (linha 108) e depois voltou para `/api/quote` (linha 117) sem citar fonte.
- **Correção:**
  - Registrar na AD-19 o plano mínimo (Startup ou superior) e o secret.
  - Trocar o gatilho "cabeçalho `Sunset`" por um teste de contrato agendado (status e esquema) e alertar em 4xx/410.
  - Passar o token para o header.
  - Planejar a migração para v2 (`/stocks/profile`, `/stocks/financial-data`, `/stocks/statistics`, `/stocks/dividends`) como item do Deferred com data.

### TC-12 — Texto do Deferred sobre `mysql-connector-j` está invertido e defasado — **baixo**

- **Evidência:** o Deferred diz "junto, subir `mysql-connector-j` 8.2.0". O repo **já** está em 8.2.0 por override (`backend/pom.xml:30,84-85`), rebaixando o 26.10.0 que o Boot 4.2 gerencia (Maven Central, 20/10/2026). O conector não depende da versão do servidor.
- **Correção:** remover o override e deixar o Boot gerenciar, como `chore` separado. Corrigir a linha do Deferred.

### TC-13 — Desalinhamento do ShedLock como pré-condição — **baixo**

- **Evidência:** `shedlock-spring` 7.12.0 convive com `shedlock-provider-jdbc-template` 5.13.0 (`backend/api/pom.xml:206-214`), e o provider 7.12.0 existe desde 27/11/2026. As AD-13, AD-17, AD-19 e AD-20 acrescentam agendadores críticos.
- **Correção:** tornar o alinhamento pré-condição da primeira história com agendador novo, com `mvn dependency:tree` sem `shedlock-core` duplicado.

### TC-14 — Toolchain Flutter sem prazo nem patch — **baixo**

- **Evidência:** o `releases_macos.json` dá como estável o 3.50.2 / Dart 3.14.2 (04/12/2026). O Dart 3.12 chegou com o Flutter 3.44.0 (18/05/2026), e a linha 3.41 tem patch 3.41.9 (Dart 3.11.5). O projeto fixa 3.41.1 (`deploy.yml:45`).
- **Correção:** subir no mínimo para 3.41.9 (mesmo Dart) e dar prazo ao item "Flutter > 3.41" do Deferred, porque o Xcode 26.2 exigido pelo Firebase 13 (TC-1) também pressiona o toolchain.

### TC-15 — Formato da exportação Kinvo sem fixture real — **baixo**

- **Evidência:** não há documentação pública do formato, nem fixture no repositório (busca por `*kinvo*` fora de `planning-artifacts` volta vazia). O addendum do PRD pede validar o mapeamento contra o arquivo real. Há relatos recentes de instabilidade na Kinvo (reclameaqui).
- **Correção:** versionar uma amostra anonimizada com data, fazer o parser falhar com erro explícito se o cabeçalho mudar e citar a fixture na AD-18.

### TC-16 — `firebase-admin` 9.12.0 e o pin de `google-auth-library` 1.58.0 — **baixo**

- **Evidência:** `backend/pom.xml:31,89-90` fixa `google-auth-library-oauth2-http` 1.58.0 em `dependencyManagement`, o que se sobrepõe ao transitivo do `firebase-admin`, que traz o `libraries-bom` do Google Cloud.
- **Correção:** na história de F8, conferir `mvn dependency:tree -pl api` e remover ou ajustar o pin se divergir.

## Itens confirmados sem ressalva

- Java 25.
- Spring Boot 4.2.0 (última no Maven Central).
- `kafka-clients` 4.4.0.
- `firebase_messaging` 17.0.1, `firebase_core` >=5.1.0 <5.2.0 e `firebase_auth` 7.0.1, com Dart mínimo correto (3.6) e dependência cruzada `firebase_core ^5.1.0` conferida.
- `firebase-admin` 9.12.0 e ShedLock 7.12.0 como últimas versões.
- FCM HTTP v1 como API vigente.
- Prazo do HeatWave 8.0 (abr/2027).
- `fastexcel` presente para o parse do xlsx.
- SSE e broadcast `user-data-purged` existentes.

## Contagem

| Severidade | Qtde |
| --- | --- |
| crítico | 0 |
| alto | 3 |
| médio | 8 |
| baixo | 5 |
