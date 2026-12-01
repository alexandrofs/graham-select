package afsdigital.grahamselect.common.user.application.repository;

import java.util.UUID;

public interface UserDataPurgePort {
    void purgeAllUserData(Long userId);

    /**
     * Expurgo atômico (hard-delete) de um CPF da Holding Familiar: posições, status de importação,
     * conexões Open Finance e o vínculo. Titular e demais membros permanecem intactos.
     */
    void purgeProfileData(String masterUserId, UUID profileId);
}
