package fr.dentaflow.facturation.application;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Réglages de la facturation, préfixe {@code dentaflow.facturation}. Un taux invalide empêche le
 * démarrage.
 *
 * @param tauxPriseEnCharge taux fictif et unique de prise en charge de la base de remboursement, de 0
 *     à 1 avec deux décimales, recopié dans chaque facture à l'émission (ADR-0020)
 */
@ConfigurationProperties("dentaflow.facturation")
@Validated
public record ProprietesFacturation(
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 2)
        BigDecimal tauxPriseEnCharge) {}
