package fr.dentaflow.agenda.domaine;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Accès aux rendez-vous. Aucune suppression : un rendez-vous s'annule. */
public interface RendezVousRepository extends Repository<RendezVous, UUID> {

    /** Écrit immédiatement, pour que la base contrôle le chevauchement dans la transaction. */
    RendezVous saveAndFlush(RendezVous rendezVous);

    void flush();

    Optional<RendezVous> findById(UUID id);

    long count();

    /** Rendez-vous qui commencent dans l'intervalle {@code [debut, fin)}, triés par heure de début. */
    @Query("select r from RendezVous r where r.debut >= :debut and r.debut < :fin order by r.debut, r.id")
    List<RendezVous> commencantEntre(Instant debut, Instant fin);

    List<RendezVous> findByPatientIdOrderByDebutDesc(UUID patientId);

    Optional<RendezVous> findFirstByPatientIdAndStatutOrderByDebutDesc(UUID patientId, StatutRendezVous statut);

    /** Lecture avec verrou partagé ({@code FOR SHARE} sur PostgreSQL) jusqu'à la fin de la transaction. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select r from RendezVous r where r.id = :id")
    Optional<RendezVous> verrouillerEnLecture(UUID id);

    boolean existsByPraticienIdAndStatutAndDebutAfter(UUID praticienId, StatutRendezVous statut, Instant apres);

    boolean existsByFauteuilIdAndStatutAndDebutAfter(UUID fauteuilId, StatutRendezVous statut, Instant apres);
}
