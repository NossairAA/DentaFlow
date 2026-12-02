package fr.dentaflow.facturation.domaine;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface FactureRepository extends JpaRepository<Facture, UUID> {

    boolean existsByRendezVousId(UUID rendezVousId);

    Optional<Facture> findByRendezVousId(UUID rendezVousId);

    List<Facture> findByPatientIdOrderByEmiseLeDescIdDesc(UUID patientId);

    /**
     * Verrouille la facture en écriture ({@code FOR UPDATE}) jusqu'à la fin de la transaction : deux
     * règlements simultanés s'exécutent l'un après l'autre (ADR-0020).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Facture f where f.id = :id")
    Optional<Facture> verrouiller(UUID id);

    /**
     * Factures, de la plus récente à la plus ancienne, filtrées par numéro ou par début du nom ou du
     * prénom normalisé, et éventuellement limitées à celles qui ont un reste dû.
     *
     * @param prefixe forme normalisée suivie de {@code %}, ou {@code %} seul pour tout lire
     * @param numero numéro en majuscules suivi de {@code %}, ou {@code %} seul
     */
    @Query("select f from Facture f"
            + " where (f.nomNormalise like :prefixe or f.prenomNormalise like :prefixe or f.numero like :numero)"
            + " and (:aRegler = false or f.partPatient >"
            + " (select coalesce(sum(p.montant), 0) from Paiement p where p.factureId = f.id)"
            + " + (select coalesce(sum(a.montant), 0) from Avoir a where a.factureId = f.id))"
            + " order by f.emiseLe desc, f.id desc")
    Page<Facture> rechercher(String prefixe, String numero, boolean aRegler, Pageable page);
}
