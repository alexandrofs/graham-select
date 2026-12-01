package afsdigital.grahamselect.common.family.application.usecase;

import afsdigital.grahamselect.common.family.application.repository.FamilyProfilePort;
import afsdigital.grahamselect.common.family.application.service.exceptions.FamilyProfileNotFoundException;
import afsdigital.grahamselect.common.user.application.repository.UserDataPurgePort;

import java.util.UUID;

/**
 * Remove definitivamente um CPF da Holding Familiar (hard-delete do vínculo e das posições, LGPD).
 */
public class UnlinkFamilyProfileUseCase {

    private final FamilyProfilePort familyProfilePort;
    private final UserDataPurgePort userDataPurgePort;

    public UnlinkFamilyProfileUseCase(FamilyProfilePort familyProfilePort, UserDataPurgePort userDataPurgePort) {
        this.familyProfilePort = familyProfilePort;
        this.userDataPurgePort = userDataPurgePort;
    }

    public void execute(UUID profileId, String masterUserId) {
        if (profileId == null) {
            throw new FamilyProfileNotFoundException("Perfil familiar não encontrado.");
        }
        if (masterUserId == null || masterUserId.isBlank()) {
            throw new IllegalArgumentException("masterUserId é obrigatório.");
        }

        familyProfilePort.findActiveByIdAndMasterUserId(profileId, masterUserId)
                .orElseThrow(() -> new FamilyProfileNotFoundException("Perfil familiar não encontrado."));

        userDataPurgePort.purgeProfileData(masterUserId, profileId);
    }
}
