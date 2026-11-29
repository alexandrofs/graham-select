package afsdigital.grahamselect.api.gps.infrastructure.spring;

import afsdigital.grahamselect.common.cerrado.application.service.CerradoAssetGradeService;
import afsdigital.grahamselect.common.gps.application.repository.GpsFundamentalsPort;
import afsdigital.grahamselect.common.gps.application.usecase.SimulateContributionGpsUseCase;
import afsdigital.grahamselect.common.gps.domain.service.ContributionGpsSimulator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GpsConfiguration {

    @Bean
    public ContributionGpsSimulator contributionGpsSimulator() {
        return new ContributionGpsSimulator();
    }

    @Bean
    public SimulateContributionGpsUseCase simulateContributionGpsUseCase(
            CerradoAssetGradeService cerradoAssetGradeService,
            GpsFundamentalsPort fundamentalsPort,
            ContributionGpsSimulator simulator
    ) {
        return new SimulateContributionGpsUseCase(cerradoAssetGradeService, fundamentalsPort, simulator);
    }
}
