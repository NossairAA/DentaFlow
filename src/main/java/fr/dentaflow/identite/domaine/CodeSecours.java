package fr.dentaflow.identite.domaine;

import fr.dentaflow.commun.Identifiants;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Code de secours à usage unique d'un compte. Seule son empreinte est conservée. */
@Entity
@Table(name = "code_secours")
public class CodeSecours {

    @Id
    private UUID id;

    private UUID utilisateurId;

    private String empreinte;

    private Instant creeLe;

    private Instant utiliseLe;

    protected CodeSecours() {
        // Pour JPA.
    }

    public CodeSecours(UUID utilisateurId, String empreinte, Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.utilisateurId = Objects.requireNonNull(utilisateurId, "Le compte est obligatoire");
        this.empreinte = Objects.requireNonNull(empreinte, "L'empreinte est obligatoire");
        this.creeLe = maintenant;
    }

    /** Consomme le code. Un code déjà utilisé n'est plus jamais accepté. */
    public void utiliser(Instant maintenant) {
        if (utiliseLe != null) {
            throw new IllegalStateException("Code de secours déjà utilisé");
        }
        utiliseLe = maintenant;
    }

    public UUID id() {
        return id;
    }

    public UUID utilisateurId() {
        return utilisateurId;
    }

    public boolean utilise() {
        return utiliseLe != null;
    }
}
