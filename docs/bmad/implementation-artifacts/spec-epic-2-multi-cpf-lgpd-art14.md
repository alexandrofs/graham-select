---
title: 'Story 2.5b: Filtro Global Multi-CPF, Badge Free/Pro e Consentimento LGPD Art. 14'
type: 'feature'
created: '2026-11-28'
status: 'done'
baseline_commit: 'main'
---

## Intent

**Problem:** Na Story 2.5 (`spec-2-5-adaptacao-visual-ingestao-b3-crud-multi-classe-holding-familiar.md`), os itens de Multi-CPF — seletor global na `_TopBar`, filtro `profileId` nos endpoints `/api/v1/portfolios/*`, badge `"Pausado no Free — Upgrade Pro"`, consentimento de representação legal para dependentes menores (LGPD Art. 14) e validação completa de expurgo Multi-CPF em `AccountDeletionIT` — foram fatiados para `deferred-work.md`.

**Approach:**
1. **Backend (`backend/common` + `backend/api`):**
   - Migration idempotente `43-add-lgpd-minor-consent-to-family-profiles.yaml` adicionando `is_minor`, `legal_guardian_consent` e `legal_guardian_consent_at` em `family_profiles`.
   - `LinkFamilyProfileUseCase` e `FamilyProfileController` exigindo `legalGuardianConsent = true` quando `isMinor = true` (LGPD Art. 14) e gravando `legalGuardianConsentAt` em `ZoneOffset.UTC`.
   - `PortfolioController` (`/api/v1/portfolios/{summary,custody,evolution}`) e use cases (`GetPortfolioSummaryUseCase`, `GetCustodyPositionsUseCase`, `GetPortfolioEvolutionUseCase`) aceitando `profileId` opcional com validação de ownership via `FamilyProfilePort` (`404` quando inexistente ou de outro usuário).
   - `AccountDeletionIT` cobrindo expurgo completo de `family_profiles` (menor com consentimento), `trades` e `b3_import_status` vinculados ao `profile_id`.
2. **Frontend (`frontend/lib/`):**
   - `MultiCpfSelector` na `_TopBar` (`main_layout.dart`) exibindo `"Pausado no Free — Upgrade Pro"` para plano Free e seletor `"Todos os CPFs"` / dependentes para Pro/Founder, propagando `profileId` para `PortfolioProvider.setActiveProfileId`.
   - `FamilyProfilesPage` (`_AddProfileDialog`) com checkbox de dependente menor e consentimento obrigatório LGPD Art. 14, além do badge `"Pausado no Free — Upgrade Pro"` no estado `premiumRequired`.

## File List

- `backend/common/src/main/resources/db/changelog/43-add-lgpd-minor-consent-to-family-profiles.yaml`
- `backend/common/src/main/resources/db/changelog/db.changelog-master.yaml`
- `backend/common/src/main/java/afsdigital/grahamselect/common/family/domain/entities/FamilyProfile.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/family/application/usecase/LinkFamilyProfileUseCase.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/family/infrastructure/persistence/jpa/entities/FamilyProfileEntity.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/family/infrastructure/persistence/jpa/FamilyProfileJpaAdapter.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/family/web/CreateFamilyProfileRequest.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/family/web/FamilyProfileResponse.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/family/web/FamilyProfileController.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/usecase/PortfolioTagFilterSupport.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/usecase/GetPortfolioSummaryUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/usecase/GetCustodyPositionsUseCase.java`
- `backend/common/src/main/java/afsdigital/grahamselect/common/portfolio/application/usecase/GetPortfolioEvolutionUseCase.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/portfolio/infrastructure/spring/PortfolioSummaryConfiguration.java`
- `backend/api/src/main/java/afsdigital/grahamselect/api/portfolio/web/PortfolioController.java`
- `backend/common/src/test/java/afsdigital/grahamselect/common/family/application/usecase/FamilyProfileUseCasesTest.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/family/web/FamilyProfileControllerIT.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/portfolio/web/PortfolioControllerIT.java`
- `backend/api/src/test/java/afsdigital/grahamselect/api/user/AccountDeletionIT.java`
- `frontend/lib/src/features/family_holding/domain/entities/family_profile_entity.dart`
- `frontend/lib/src/features/family_holding/data/models/family_profile_model.dart`
- `frontend/lib/src/features/family_holding/data/datasources/family_profile_remote_datasource.dart`
- `frontend/lib/src/features/family_holding/domain/repositories/family_profile_repository.dart`
- `frontend/lib/src/features/family_holding/data/repositories/family_profile_repository_impl.dart`
- `frontend/lib/src/features/family_holding/presentation/providers/family_profile_provider.dart`
- `frontend/lib/src/features/family_holding/presentation/pages/family_profiles_page.dart`
- `frontend/lib/src/features/family_holding/presentation/widgets/multi_cpf_selector.dart`
- `frontend/lib/src/core/widgets/main_layout.dart`
- `frontend/lib/src/features/portfolio/data/datasources/portfolio_remote_data_source.dart`
- `frontend/lib/src/features/portfolio/domain/repositories/portfolio_repository.dart`
- `frontend/lib/src/features/portfolio/data/repositories/portfolio_repository_impl.dart`
- `frontend/lib/src/features/portfolio/presentation/providers/portfolio_provider.dart`
- `frontend/test/features/family_holding/family_profiles_page_test.dart`
- `frontend/test/features/family_holding/multi_cpf_selector_test.dart`
