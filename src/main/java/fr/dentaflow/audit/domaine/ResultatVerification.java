package fr.dentaflow.audit.domaine;

import fr.dentaflow.audit.domaine.VerificateurChaine.Anomalie;

/**
 * Résultat d'une vérification de la chaîne du journal.
 *
 * @param integre vrai si aucune anomalie n'a été trouvée
 * @param entreesVerifiees nombre d'entrées reconnues intègres avant la première anomalie
 * @param numeroEnDefaut numéro de la première entrée fautive, absent si la chaîne est intègre
 * @param anomalie nature de l'anomalie, absente si la chaîne est intègre
 */
public record ResultatVerification(boolean integre, long entreesVerifiees, Long numeroEnDefaut, Anomalie anomalie) {}
