package fr.dentaflow.identite.domaine;

import fr.dentaflow.identite.Role;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Accès aux comptes. Aucune suppression : un compte se désactive. */
public interface UtilisateurRepository extends Repository<Utilisateur, UUID> {

    Utilisateur save(Utilisateur utilisateur);

    Optional<Utilisateur> findById(UUID id);

    Optional<Utilisateur> findByIdentifiant(String identifiant);

    boolean existsByIdentifiant(String identifiant);

    Page<Utilisateur> findAllByOrderByIdentifiantAsc(Pageable page);

    List<Utilisateur> findByRoleAndActifTrueOrderByNomAfficheAsc(Role role);

    /** Lit le compte en le verrouillant jusqu'à la fin de la transaction, pour sérialiser les échecs. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Utilisateur u where u.id = :id")
    Optional<Utilisateur> verrouillerParId(UUID id);

    @Query("select new fr.dentaflow.identite.domaine.EtatSecurite(u.actif, u.versionSecurite)"
            + " from Utilisateur u where u.id = :id")
    Optional<EtatSecurite> etatSecurite(UUID id);
}
