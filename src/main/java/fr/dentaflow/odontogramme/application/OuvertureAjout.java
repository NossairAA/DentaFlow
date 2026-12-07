package fr.dentaflow.odontogramme.application;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Possibilité, pour le dentiste connecté, d'ajouter un acte oublié à un rendez-vous terminé.
 *
 * @param possible vrai si l'ajout est accepté maintenant
 * @param dateSoin jour du rendez-vous, qui sera le jour de l'acte et fixera son tarif
 * @param ouvertJusquAu fin du délai d'ajout, absente si le rendez-vous n'est pas terminé
 * @param raison explication lisible quand l'ajout est refusé, absente sinon
 */
public record OuvertureAjout(boolean possible, LocalDate dateSoin, Instant ouvertJusquAu, String raison) {}
