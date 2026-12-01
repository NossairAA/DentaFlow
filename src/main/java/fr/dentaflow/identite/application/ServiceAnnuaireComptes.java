package fr.dentaflow.identite.application;

import fr.dentaflow.identite.AnnuaireComptes;
import fr.dentaflow.identite.FicheCompte;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implémentation de l'annuaire en lecture seule exposé aux autres modules (ADR-0017). */
@Service
@Transactional(readOnly = true)
class ServiceAnnuaireComptes implements AnnuaireComptes {

    private final UtilisateurRepository utilisateurs;

    ServiceAnnuaireComptes(UtilisateurRepository utilisateurs) {
        this.utilisateurs = utilisateurs;
    }

    @Override
    public Optional<FicheCompte> compte(UUID id) {
        return utilisateurs
                .findById(Objects.requireNonNull(id, "L'identifiant est obligatoire"))
                .map(ServiceAnnuaireComptes::fiche);
    }

    @Override
    public List<FicheCompte> comptesActifs(Role role) {
        return utilisateurs
                .findByRoleAndActifTrueOrderByNomAfficheAsc(Objects.requireNonNull(role, "Le rôle est obligatoire"))
                .stream()
                .map(ServiceAnnuaireComptes::fiche)
                .toList();
    }

    private static FicheCompte fiche(Utilisateur compte) {
        return new FicheCompte(compte.id(), compte.nomAffiche(), compte.role(), compte.actif());
    }
}
