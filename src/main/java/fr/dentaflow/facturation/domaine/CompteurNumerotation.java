package fr.dentaflow.facturation.domaine;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compteur annuel des numéros, sans trou (ADR-0007, ADR-0020).
 *
 * <p>Une seule instruction crée le compteur de l'année au premier usage ou l'incrémente. Elle
 * verrouille la ligne jusqu'à la fin de la transaction de l'appelant : deux émissions simultanées
 * s'exécutent l'une après l'autre, et une transaction annulée rend son numéro.
 */
@Repository
public class CompteurNumerotation {

    private final JdbcClient jdbc;

    CompteurNumerotation(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Prochain numéro de la série pour l'année, dans la transaction de l'appelant, qui doit exister. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String suivant(TypeNumero type, int annee) {
        int rang = jdbc.sql("""
                        insert into compteur_numerotation (type, annee, dernier_numero) values (:type, :annee, 1)
                        on conflict (type, annee)
                        do update set dernier_numero = compteur_numerotation.dernier_numero + 1
                        returning dernier_numero""")
                .param("type", type.name())
                .param("annee", annee)
                .query(Integer.class)
                .single();
        return type.formater(annee, rang);
    }
}
