package afsdigital.grahamselect.api.user.infrastructure.spring;

import afsdigital.grahamselect.common.user.application.repository.AccountDeletionRequestRepository;
import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import afsdigital.grahamselect.common.user.application.repository.UserDataPurgePort;
import afsdigital.grahamselect.common.user.application.usecase.ExecuteAccountPurgeUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountPurgeSchedulerBackfillTest {

    private final UserDataPurgePort purgePort = mock(UserDataPurgePort.class);
    private final AccountPurgeScheduler scheduler = new AccountPurgeScheduler(
            mock(AccountDeletionRequestRepository.class), mock(ExecuteAccountPurgeUseCase.class),
            mock(PurgedSubjectPort.class), purgePort, mock(PlatformTransactionManager.class));

    @Test
    void shouldDelegateBackfillToPurgePort() {
        scheduler.purgeInactiveFamilyProfiles();

        verify(purgePort).purgeInactiveProfiles();
    }

    @Test
    void shouldSwallowBackfillFailureSoTheScheduleKeepsRunning() {
        when(purgePort.purgeInactiveProfiles()).thenThrow(new IllegalStateException("db down"));

        assertThatCode(scheduler::purgeInactiveFamilyProfiles).doesNotThrowAnyException();
    }

    @Test
    void shouldRunDailyWithInitialDelay() throws Exception {
        Scheduled scheduled = AccountPurgeScheduler.class
                .getMethod("purgeInactiveFamilyProfiles").getAnnotation(Scheduled.class);

        assertThat(scheduled.fixedRate()).isEqualTo(86400000L);
        assertThat(scheduled.initialDelay()).isPositive();
    }
}
