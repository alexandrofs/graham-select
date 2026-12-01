workspace {

    model {

        user = person "Investidor" {
            description "Usuário que deseja identificar empresas de valor para investir."
        }

        whatsappCloudApi = softwareSystem "Meta WhatsApp Cloud API" {
            description "Gateway externo para entrega de alertas financeiros via WhatsApp."
        }

        browserPushServices = softwareSystem "Browser Push Services (W3C Web Push)" {
            description "Serviços de Push dos navegadores (FCM, Mozilla Autopush, Apple Push) via protocolo W3C Web Push e autenticação VAPID (RFC 8291/8292)."
        }

        vertexAi = softwareSystem "Google Cloud Vertex AI (Enterprise ZDR)" {
            description "API corporativa Vertex AI (gemini-2.5-flash) sob contrato Enterprise Zero Data Retention para diagnósticos percentuais de carteira."
        }

        softwareSystem = softwareSystem "GrahamSelect" {
        
            description "Aplicativo para calcular as 10 empresas mais baratas usando a regra de Benjamin Graham."
            
            kafka = container "Kafka" {
                description "Sistema de mensageria usado para a ingestão e processamento de dados"
                technology "Apache Kafka"
                tags "kafka"
            }
            
            database = container "Database" {
                description "Armazena os dados financeiros e resultados do cálculo"
                technology "MySql"
                tags "database"
            }       

            apiApplication = container "API (Spring Boot)" {
                description "API RESTful para fornecer dados das empresas mais baratas"
                technology "Java, Spring Boot"
                apiController = component "API Controller" {
                    description "Exposição dos endpoints para acessar os dados das empresas"
                    technology "Spring MVC"
                }
                geradorEventosService = component "Event Generator Service" {
                    description "Serviço geração dos eventos com dados das empresas"
                    technology "Java Service"
                }
                producerService = component "Producer Service" {
                    description "Publica eventos com dados das empresas no Kafka"
                    technology "Java Service"
                }
                companyFinancialDataRepository = component "Repositório de dados financeiros empresas" {
                    description "Serviço de repositório de empresas"
                    technology "JPA"
                    companyFinancialDataRepository -> database "Consulta tabela de dados de empresas"
                }
                rankCompaniesService = component "Rank Companies Service" {
                    description "Serviço de cáculo de ranking das empresas"
                    rankCompaniesService -> companyFinancialDataRepository "Consulta tabela de dados de empresas"
                }
                whatsappNotificationsService = component "WhatsApp Notifications Service" {
                    description "Gerencia preferências LGPD, gatilhos de rebalanceamento, marcos de metas, proventos e histórico de envios WhatsApp"
                    technology "Java Service, ShedLock, RestClient"
                    whatsappNotificationsService -> database "Lê e grava preferências e logs de envio WhatsApp"
                    whatsappNotificationsService -> whatsappCloudApi "Envia alertas via WhatsApp Cloud API (ou Mock local)"
                }
                webPushNotificationsService = component "Web Push Notifications Service" {
                    description "Gerencia preferências LGPD, assinaturas de navegadores, avaliação de Zona de Compra Graham, disparo VAPID/RFC 8291 e histórico de logs"
                    technology "Java Service, ShedLock, RestClient, JDK 21 Crypto"
                    webPushNotificationsService -> database "Lê e grava preferências, assinaturas e logs de Web Push"
                    webPushNotificationsService -> browserPushServices "Envia alertas cifrados via VAPID RFC 8291/8292 (ou Mock local)"
                }
                founderQuotaService = component "Founder Quota Service" {
                    description "Gerencia o controle transacional atômico do lote de Membros Founders (tb_founder_quota) e concessão de planos comerciais"
                    technology "Java Service, Spring JDBC, JPA"
                    founderQuotaService -> database "Decrementa atomicamente tb_founder_quota e consulta vagas restantes"
                }
                cerradoService = component "Cerrado Strategy Service" {
                    description "Gerencia templates, metas de Macro Classes e notas de qualidade (1-10) com cálculo de teto de risco e quarentena via CerradoAllocationEngine"
                    technology "Java Service, Spring Data JPA"
                    cerradoService -> database "Lê e grava tb_cerrado_preferences, tb_cerrado_asset_grade e invalida tb_ai_diagnostic_cache"
                }
                grahamValuationEngine = component "Graham Valuation Engine" {
                    description "Serviço de domínio puro para cálculo de Valor Intrínseco e Margem de Segurança de Graham integrado ao GPS de Aporte"
                    technology "Java Domain Service"
                }
                contributionGpsSimulator = component "Contribution GPS Simulator" {
                    description "Simulador stateless de aportes com priorização por defasagem relativa, cotas inteiras, transbordamento e multiplicador de Graham"
                    technology "Java Domain Service"
                    contributionGpsSimulator -> grahamValuationEngine "Calcula VI e Margem de Segurança para aplicar bônus de prioridade"
                }
                contributionGpsApi = component "Contribution GPS API" {
                    description "Caso de uso e endpoint POST /api/v1/gps/simulate: orquestra metas do Cerrado, custódia, fundamentos de Graham e simulador; Free recebe apenas agregação por Macro Classe; inclui disclaimer CVM"
                    technology "Spring REST Controller, Java Application Service"
                    contributionGpsApi -> cerradoService "Resolve metas efetivas, tetos e quarentenas do usuário"
                    contributionGpsApi -> contributionGpsSimulator "Executa simulação stateless do aporte"
                    contributionGpsApi -> database "Lê custódia, cotações e fundamentos (LPA/VPA) mais recentes"
                }
                marketDataCircuitBreaker = component "Market Data Circuit Breaker & Quarantine" {
                    description "Monitora oscilações diárias (> 40%), ativa quarentena persistente de eventos corporativos, congela cotações e expõe override manual"
                    technology "Java Domain Service, Spring Data JPA"
                    marketDataCircuitBreaker -> database "Lê e grava tb_market_ticker_quarantine"
                    marketDataCircuitBreaker -> cerradoService "Propaga quarentena de ativos e desfaz no override"
                    marketDataCircuitBreaker -> kafka "Suspende envio em anomalia e republica cotação pós-override"
                }
                kernoAiDiagnosticService = component "Kerno AI Diagnostic Service" {
                    description "Agrega snapshot determinístico e métricas locais em R$, sanitiza via PiiSanitizer, serve cache 24h, verifica cota FinOps (5/dia) antes do envio, aguarda resposta Kafka por até 15s e debita cota somente após sucesso LLM; fallback determinístico local em timeout/falha/Free"
                    technology "Java Service, Spring Kafka, CompletableFuture"
                    kernoAiDiagnosticService -> database "Lê/grava tb_ai_diagnostic_cache (inclui feedback SM-5 com anti-IDOR) e tb_ai_usage_counter"
                    kernoAiDiagnosticService -> kafka "Publica ai-diagnostic-requested (snapshot percentual sanitizado, zero PII/R$)"
                    kernoAiDiagnosticService -> cerradoService "Lê metas por Macro Classe e notas de qualidade"
                }
                kernoAiCompletedConsumer = component "Kerno AI Completed Consumer" {
                    description "Listener broadcast (group-id por pod com random.uuid) de ai-diagnostic-completed que completa o CompletableFuture pendente do requestId"
                    technology "Kafka Listener"
                    kafka -> kernoAiCompletedConsumer "Entrega ai-diagnostic-completed (broadcast multi-pod)"
                    kernoAiCompletedConsumer -> kernoAiDiagnosticService "Completa requisição pendente por requestId"
                }
                userPurgeSessionCleanup = component "User Purge Session Cleanup" {
                    description "Após o commit do expurgo de conta, encerra no pod local requisições de IA e emitters SSE e publica user-data-purged (somente IDs técnicos)"
                    technology "Spring TransactionalEventListener, Spring Kafka"
                    userPurgeSessionCleanup -> kafka "Publica user-data-purged"
                }
                inactiveProfileBackfill = component "Inactive Profile Backfill" {
                    description "Job diário (AccountPurgeScheduler + UserDataPurgeAdapter) que expurga, uma transação por CPF e com guard FOR UPDATE de is_active=false, vínculos family_profiles desvinculados antes da Story 5.5"
                    technology "Spring Scheduled, JdbcTemplate"
                    inactiveProfileBackfill -> database "Expurga trades, b3_import_status, open_finance_* e vínculo de CPFs inativos"
                }
                userDataPurgedConsumer = component "User Data Purged Consumer" {
                    description "Listener broadcast (group-id por pod com random.uuid) de user-data-purged que cancela pendências de IA e fecha emitters SSE do usuário expurgado em cada pod"
                    technology "Kafka Listener"
                    kafka -> userDataPurgedConsumer "Entrega user-data-purged (broadcast multi-pod)"
                    userDataPurgedConsumer -> userPurgeSessionCleanup "Executa cleanup local idempotente"
                }
                apiController -> geradorEventosService 
                apiController -> rankCompaniesService
                apiController -> whatsappNotificationsService "Expõe endpoints /api/v1/notifications/whatsapp/*"
                apiController -> webPushNotificationsService "Expõe endpoints /api/v1/notifications/web-push/*"
                apiController -> founderQuotaService "Expõe GET /api/v1/founders/slots e aloca vagas Founders no onboarding OAuth2"
                apiController -> cerradoService "Expõe endpoints /api/v1/cerrado/templates, /api/v1/cerrado/preferences e /api/v1/cerrado/grades"
                apiController -> contributionGpsApi "Expõe POST /api/v1/gps/simulate"
                apiController -> kernoAiDiagnosticService "Expõe GET/POST /api/v1/ai/diagnostic e POST /api/v1/ai/diagnostic/feedback"
                apiController -> marketDataCircuitBreaker "Expõe POST /api/v1/market/tickers/{ticker}/override-quarantine (restrito a quem possui o ativo), GET /api/v1/market/tickers/{ticker}/quarantine e GET /api/v1/market/tickers/quarantines"
                geradorEventosService -> producerService
                producerService -> kafka "Publica evento de dados de empresas"
            }
            
            webApplication = container "Frontend (Flutter)" {
                description "Interface gráfica para interação do usuário"
                technology "Flutter"
                webApplication -> apiController "Chama API de consulta de empresas mais baratas"
                webApplication -> apiController "Chama API de Upload de arquivo de dados"
                webApplication -> browserPushServices "Registra service worker e subscreve a notificações push"
                webApplication -> contributionGpsApi "Simula aporte via POST /api/v1/gps/simulate (tela GPS de Aporte)"
                webApplication -> marketDataCircuitBreaker "Lista quarentenas via GET /api/v1/market/tickers/quarantines e retoma cotação via POST /api/v1/market/tickers/{ticker}/override-quarantine (Carteira e GPS de Aporte)"
            }
            
            dataProcessor = container "Financial Data Processor" {
                description "Processamento de dados financeiros"
                technology "Java, Spring Boot"
                companyFinancialDataRepository1 = component "Repositório de dados financeiros empresas" {
                    description "Serviço de repositório de empresas"
                    technology "JPA"
                    companyFinancialDataRepository1 -> database "Lê e grava na tabela de dados de empresas"
                }                
                companyRepository = component "Repositório de empresas" {
                    description "Serviço de repositório de empresas"
                    technology "JPA"
                    companyRepository -> database "Lê e grava na tabela de empresas"
                }                
                calculationService = component "Calculation Service" {
                    description "Realiza o cálculo de valor intrínseco das empresas"
                    technology "Java Service"
                    calculationService -> companyRepository "Gravar novas empresas"
                    calculationService -> companyFinancialDataRepository1 "Grava novos dados financeiros"
                }                
                consumer = component "New financial data Consumer" {
                    description "Consome os eventos de novos dados financeiros"
                    technology "Kafka Listener"
                    kafka -> consumer
                    consumer -> calculationService
                }
                postGenerationValidator = component "Post-Generation Validator" {
                    description "Valida ancoragem numérica (±0.1 / ±0.01 HHI), tickers permitidos e filtro léxico CVM 19/20"
                    technology "Java Service"
                }
                deterministicFallbackGenerator = component "Deterministic Portfolio Fallback Generator" {
                    description "Gera diagnóstico quantitativo local em 4 blocos quando o LLM falha, excede 15s ou viola CVM/ancoragem"
                    technology "Java Service"
                }
                aiDiagnosticRequestedConsumer = component "AI Diagnostic Requested Consumer" {
                    description "Consome ai-diagnostic-requested, descarta pedidos com mais de 15s (FinOps), executa AiPortfolioAnalyzerPort e publica ai-diagnostic-completed"
                    technology "Kafka Listener"
                    kafka -> aiDiagnosticRequestedConsumer "Entrega ai-diagnostic-requested"
                    aiDiagnosticRequestedConsumer -> kafka "Publica ai-diagnostic-completed"
                }
                vertexAiGeminiAdapter = component "Vertex AI Gemini Adapter" {
                    description "Implementa AiPortfolioAnalyzerPort via RestClient (timeout 15s, OAuth2 ADC, gemini-2.5-flash, ZDR)"
                    technology "Java Service, RestClient, Google Auth"
                    vertexAiGeminiAdapter -> vertexAi "Envia snapshot sanitizado (ZDR, gemini-2.5-flash, timeout 15s)"
                    vertexAiGeminiAdapter -> postGenerationValidator "Valida blocos gerados contra alucinações e CVM 19/20"
                    vertexAiGeminiAdapter -> deterministicFallbackGenerator "Aciona fallback local sem retry síncrono"
                }
                aiDiagnosticRequestedConsumer -> vertexAiGeminiAdapter "Executa diagnóstico via AiPortfolioAnalyzerPort"
            }
    
        }

        user -> softwareSystem "Consulta e analisa as empresas mais baratas"

        user -> webApplication "Usa"
        
        dev = deploymentEnvironment "Dev" {
            deploymentNode "Kubernetes Cluster" {
                containerInstance apiApplication
                containerInstance dataProcessor
                containerInstance webApplication
                containerInstance database
                containerInstance kafka
            }
        }
    }

    views {
        systemContext softwareSystem {
            include *
        }

        container softwareSystem {
            include *
        }

        component apiApplication {
            include *
            autolayout lr
        }
        
        component dataProcessor {
            include *
            autolayout lr
        }
        
        deployment * dev {
            include *
        }

        styles {
            element database {
                shape Cylinder
            }
            element kafka {
                shape Pipe
            }
        }


        theme default


    }


}
