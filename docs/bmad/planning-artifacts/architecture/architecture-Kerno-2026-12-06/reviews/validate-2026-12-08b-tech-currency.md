---
review: tech-currency
target: docs/bmad/planning-artifacts/architecture/architecture-Kerno-2026-12-06/ARCHITECTURE-SPINE.md
lens: cada decisão comprometida foi pesquisada na web ou checada contra a realidade, e não afirmada de memória?
date: 2026-12-08
spine_updated: 2026-12-08
verdict: APROVAR COM RESSALVAS
---

# Revisão de atualidade tecnológica (segunda passada de 2026-12-08)

## Veredito

**APROVAR COM RESSALVAS.** Nenhum achado crítico, 2 altos, 4 médios e 6 baixos.

As versões da tabela Stack conferem com as fontes vivas. Os três altos da passada anterior (Firebase e iOS, Graph API v21, fonte CVM sem plano B) e os médios sobre FID e setup nativo foram incorporados. Os dois altos desta passada são premissas operacionais que a spine afirma e o repositório desmente.

## Conferido hoje

| Item da spine | Fonte | Resultado |
| --- | --- | --- |
| Java 25, Spring Boot 4.2.0, kafka-clients 4.4.0 | `backend/pom.xml`; Maven Central; BOM 4.2.0 | confirmado |
| ShedLock 7.12.0 (provider em 5.13.0) | Maven Central; `backend/api/pom.xml` | confirmado |
| firebase-admin 9.12.0; `fid`/`fids` | Maven Central; release notes Admin Java (9.10.0 deprecou `token`) | confirmado |
| firebase_messaging 17.0.1, firebase_core 5.1.0, firebase_auth 7.0.1; as seguintes exigem Dart 3.12 | API do pub.dev | confirmado |
| FID no app | changelog do firebase_messaging 17.0.0 | confirmado |
| Firebase Apple SDK 13: sem CocoaPods, Xcode ≥ 26.2, iOS 15 | release notes do Firebase iOS | confirmado, mas ver M-1 |
| Android minSdk 24 exigido pelo BoM 35 | Flutter 3.41.1 local: `minSdkVersion = 24` | atendido |
| Apple: upload exige Xcode 26 desde 28/04/2026 | developer.apple.com | compatível com "≥ 26.2" |
| Graph API v21.0 expira em 21/01/2027; atual v26.0 | changelog da Meta | confirmado |
| MySQL HeatWave 8.0 até abr/2027 | blogs.oracle.com | confirmado |
| Brapi: `/api/quote` não está deprecada; endpoints deprecados enviam `Sunset` | brapi.dev/docs/versioning | confirmado. A passada anterior (TC-11) errou ao dizer que o cabeçalho não era documentado |
| Kafka suportados: 4.4.0, 4.3.2, 4.2.2; 4.3.1 arquivada | kafka.apache.org; Docker Hub | ver M-2 |
| Identificadores do código: cron das 21h, `uq_dividend_announcements_ticker_com_type_rate`, `uq_family_profiles_master_cpf`, `DEFAULT_QUALITY_GRADE = 6`, `QUARENTENA_EVENTO_CORPORATIVO` | grep no repo | confirmado |

**Não confirmado nesta passada:**

- A página da B3 não retornou conteúdo útil: ficam sem confirmação os zips anuais, mensais e diários, o nome `SeriesHistoricas_Layout.pdf` e o texto dos termos (a passada anterior registrou a vedação de coleta automatizada).
- O dicionário do informe mensal de FII da CVM não foi aberto. A AD-17 trata a fonte como candidata de spike, o que é aceitável.
- O formato do xlsx do Kinvo não tem documentação pública.
- Compatibilidade de `google_sign_in_ios` 5.9.0 com o Firebase Apple SDK 13 via SPM.

## Achados altos

### A-1. O `TeamAlertPort` cai num gateway mock em produção

- **Evidência:**
  - `helm/graham-select/values.yaml` define `WHATSAPP_PROVIDER: "mock"`, o `configmap.yaml` usa `mock` como default e o `deploy.yml` não sobrescreve o valor.
  - `MockWhatsappGatewayAdapter` apenas registra um log e devolve **sucesso**.
- **Impacto:**
  - A AD-24 faz do `TeamAlertPort` o único caminho de alerta (agenda, DLQ, `FAILED`, `Sunset`) e declara que previne "alertas para lugar nenhum".
  - Mesmo com v26.0 e template aprovado, nada é enviado, e a regra "falha registrada em `ERROR`" nunca dispara.
  - A spine reusou o port existente sem conferir a configuração efetiva.
- **Correção:** a história de higiene precisa incluir:
  - `WHATSAPP_PROVIDER=meta` no Helm;
  - confirmar que os secrets `WHATSAPP_META_*` estão preenchidos, o que não é verificável pelo repo;
  - o número do time e o nome do template nos quatro lugares exigidos pelo AGENTS.md;
  - um envio real como critério de aceite;
  - falhar ou logar `ERROR` se o provider for `mock` em `prod`.

### A-2. O "CI" que a AD-24 pressupõe não existe, e suspender o gatilho do `deploy.yml` reduz a cobertura

- **Evidência:**
  - Os testes `*IT` do `api` (inclusive `AccountDeletionIT`) e o `helm lint`/`helm template` rodam **só** no job `validate` do `deploy.yml`.
  - O outro workflow de backend, `build.yml`, roda apenas `mvn compile` e `mvn test`, que pulam os `*IT`.
  - Não há `testcontainers-kafka` nos poms, e os ITs do `valuation-service` não rodam em workflow nenhum.
- **Impacto:**
  - A AD-24 diz que "as histórias entram na `main` normalmente, com o CI" e que "o E2E de replay e chaves roda no CI com Testcontainers (MySQL + Kafka)".
  - Ao tirar o gatilho `push`, todo o épico do livro (LGPD, persistência, cálculo financeiro) passa a entrar na `main` sem nenhum IT automático.
  - O `PurgeCoverageIT` e os ITs de concorrência (AD-13, AD-21) não têm onde rodar.
- **Correção:** na mesma primeira história do épico:
  - mover o `validate` para um workflow próprio em `push` e `pull_request`, suspendendo só `build-and-push` e `deploy`;
  - adicionar `testcontainers-kafka` (2.0.5, gerenciado pelo Boot);
  - executar os ITs com Docker dos módulos `api` e `valuation-service`.

## Achados médios

### M-1. A justificativa para migrar o iOS para SPM é mais forte que a realidade, e falta o passo que a ativa

- `firebase_core` 5.1.0 e `firebase_messaging` 17.0.1 **ainda publicam podspec**. Com CocoaPods, fixam o Firebase Apple SDK 12.19.3 (`ios/firebase_sdk_version.rb`). O SDK 13.1.1 só entra via `Package.swift`.
- Logo, o upgrade compila sem SPM, mas fica preso à linha 12.x, sem novas versões. Migrar continua sendo uma boa escolha, mas não é obrigatória.
- No Flutter 3.41.1 o SPM é opt-in (o padrão veio na 3.44). Sem `enable-swift-package-manager`, o build segue em CocoaPods e o aceite "`flutter build ios` verde" passa sem migrar nada. O `project.pbxproj` não tem nenhuma referência SwiftPM hoje.
- **Correção:** reescrever o parêntese da AD-20, exigir a flag `enable-swift-package-manager: true` no pubspec e incluir no aceite a conferência da versão 13.x resolvida. Plugins sem suporte a SPM podem continuar em CocoaPods (modo híbrido).

### M-2. O piso do broker "≥ 4.3.1" aponta para uma release arquivada (TC-6 não corrigido)

- As releases suportadas são 4.4.0, 4.3.2 e 4.2.2. A tag `latest` do Docker Hub ainda é a 4.3.1 (mesmo digest).
- **Correção:** fixar `apache/kafka:4.4.0`, alinhado ao `kafka-clients`, e proibir `latest`.

### M-3. Os changelogs do livro não têm exigência de teste em MySQL 8.4 (TC-9 não corrigido)

- O HeatWave não permite criar instância 8.0 nova, e restaurar um backup OCI numa instância nova sobe em 8.4. O upgrade forçado vem após abr/2027.
- O "backup lógico" da AD-24 restaurado na instância atual não é afetado, mas qualquer recuperação em instância nova é.
- O único Testcontainers MySQL usa `mysql:8.0.28`.
- **Correção:** os ITs de chaves, expurgo e changelog devem rodar em `mysql:8.4` e na versão menor realmente em produção (a conferir na console).

### M-4. COTAHIST: a spine resolve a coleta, mas não o direito de uso (TC-10 não corrigido)

- O item de Deferred fala só em "coleta automatizada". A passada anterior registrou que os termos da B3 limitam o dado a consulta informativa, e o produto o usa para cota e TWR em planos pagos.
- **Correção:** registrar a questão de uso comercial como pendência jurídica (owner Alex) antes da história da AD-19.

## Achados baixos

- **B-1. Brapi:** o plano contratado não está registrado, e a cobertura de proventos depende dele (um 403 indica o plano exigido). O adapter envia o `token` na query. A v2 é a superfície recomendada.
- **B-2. `mysql-connector-j`:** o Deferred diz "subir `mysql-connector-j` 8.2.0". O repo já está em 8.2.0 por override, abaixo do 26.10.0 gerenciado pelo Boot 4.2. Redigir como "remover o override".
- **B-3. Kafka no Helm:** a AD-24 pede PVC e criação explícita de tópicos, mas o chart tem só `deployment.yaml` e `service.yaml` e `persistence.enabled: false`. É trabalho novo (PVC ou StatefulSet, Job de tópicos) a declarar na história.
- **B-4. Flutter 3.41.1:** a linha tem patches posteriores com o mesmo Dart, segundo a passada anterior (3.41.9, não reconferido hoje). A máquina de build usa Xcode 27.2. O projeto já declara `UIApplicationSceneManifest`, exigido pelo SDK do iOS 27, mas o build 3.41.1 com Xcode 27.2 não foi verificado. Incluir no aceite da história de upgrade um lançamento em dispositivo.
- **B-5. `google-auth-library` 1.58.0:** o pin no parent pode divergir do transitivo do `firebase-admin` 9.12.0. Conferir com `mvn dependency:tree` na história de F8.
- **B-6. Fixture do Kinvo:** a AD-18 não exige amostra real anonimizada do xlsx, ao contrário da AD-19 (COTAHIST) e da AD-17 (spike). Exigir a fixture e falha explícita se o cabeçalho mudar.

## Observação fora da lente (não contada)

`frontend/ios/Runner/AppDelegate.swift` usa `applicationWillResignActive` e `applicationDidBecomeActive` para o overlay de privacidade. Num app que adotou UIScene, o UIKit não chama esses métodos do app delegate. Vale testar em dispositivo se o overlay ainda aparece.

## Fontes

- https://kafka.apache.org/community/downloads/
- https://developers.facebook.com/docs/graph-api/changelog/versions
- https://firebase.google.com/support/release-notes/ios
- https://firebase.google.com/support/release-notes/admin/java
- https://pub.dev (API de pacotes e arquivos publicados)
- https://repo1.maven.org/maven2/
- https://hub.docker.com/r/apache/kafka/tags
- https://blogs.oracle.com/mysql/extending-mysql-8-0-support-in-mysql-heatwave
- https://brapi.dev/docs/versioning e https://brapi.dev/llms.txt
- https://developer.apple.com/news/upcoming-requirements/
- https://docs.flutter.dev/packages-and-plugins/swift-package-manager/for-app-developers
