package fr.dentaflow.facturation.application;

import fr.dentaflow.facturation.domaine.Facture;
import fr.dentaflow.facturation.domaine.Reglement;

/** Facture d'une liste, avec sa situation de règlement calculée. */
public record FactureResumee(Facture facture, Reglement reglement) {}
