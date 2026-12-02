package fr.dentaflow.odontogramme.application;

import fr.dentaflow.commun.RendezVousId;
import fr.dentaflow.odontogramme.ActeFacturable;
import fr.dentaflow.odontogramme.ActesRealises;
import fr.dentaflow.odontogramme.domaine.ActeRealise;
import fr.dentaflow.odontogramme.domaine.ActeRealiseRepository;
import fr.dentaflow.odontogramme.domaine.NatureActe;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implémentation de l'API publique du schéma dentaire, pour la facturation. */
@Service
@Transactional(readOnly = true)
class ServiceActesRealises implements ActesRealises {

    private final ActeRealiseRepository actes;

    ServiceActesRealises(ActeRealiseRepository actes) {
        this.actes = actes;
    }

    @Override
    public List<ActeFacturable> facturables(RendezVousId rendezVousId) {
        List<ActeRealise> duRendezVous = actes.findByRendezVousIdOrderByEnregistreLeAscIdAsc(rendezVousId.valeur());
        Set<UUID> annules = duRendezVous.stream()
                .filter(acte -> acte.nature() == NatureActe.ANNULATION)
                .map(ActeRealise::acteAnnuleId)
                .collect(Collectors.toSet());
        return duRendezVous.stream()
                .filter(acte -> acte.nature() == NatureActe.REALISE && !annules.contains(acte.id()))
                .map(acte -> new ActeFacturable(
                        acte.id(),
                        acte.code(),
                        acte.libelle(),
                        acte.dent() == null ? null : acte.dent().valeur(),
                        acte.montant(),
                        acte.baseRemboursement(),
                        acte.dateActe()))
                .toList();
    }
}
