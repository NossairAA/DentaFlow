package fr.dentaflow.identite.domaine;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Codes de secours des comptes. */
public interface CodeSecoursRepository extends Repository<CodeSecours, UUID> {

    CodeSecours save(CodeSecours code);

    Optional<CodeSecours> findByUtilisateurIdAndEmpreinteAndUtiliseLeIsNull(UUID utilisateurId, String empreinte);

    long countByUtilisateurIdAndUtiliseLeIsNull(UUID utilisateurId);

    /** Retire tous les codes d'un compte, à la régénération ou à la désactivation. */
    @Modifying
    @Query("delete from CodeSecours c where c.utilisateurId = :utilisateurId")
    void supprimerTous(UUID utilisateurId);
}
