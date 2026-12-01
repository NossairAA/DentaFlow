package fr.dentaflow.patients.infrastructure;

import fr.dentaflow.patients.domaine.DonneesPatient;
import fr.dentaflow.patients.domaine.ObjetConsentement;
import fr.dentaflow.patients.domaine.Severite;
import fr.dentaflow.patients.domaine.TypeAntecedent;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Génère un jeu de patients fictifs réaliste et reproductible pour la démonstration.
 *
 * <p>Même graine, même date de référence : même jeu. Les noms associent au hasard des noms de famille
 * et des prénoms courants en France, choisis selon la génération. Courriels en {@code example.test},
 * domaine réservé aux tests (RFC 2606). Téléphones dans la tranche {@code 01 99 00}, réservée à la
 * fiction. Adresses construites à partir de noms de voie génériques. Le dossier médical suit l'âge :
 * orthodontie chez l'enfant, dents de sagesse chez le jeune adulte, traitements chroniques chez le
 * senior.
 */
final class GenerateurPatientsDemonstration {

    static final int NOMBRE_PATIENTS = 80;
    static final long GRAINE = 2026L;
    static final String PREFIXE_TELEPHONE = "01 99 00";

    private static final int NOMBRE_ENFANTS = 18;
    private static final int NOMBRE_SENIORS = 20;

    private static final List<String> NOMS = List.of(
            "Martin",
            "Bernard",
            "Dubois",
            "Thomas",
            "Robert",
            "Richard",
            "Petit",
            "Durand",
            "Leroy",
            "Moreau",
            "Simon",
            "Laurent",
            "Lefebvre",
            "Michel",
            "Garcia",
            "David",
            "Bertrand",
            "Roux",
            "Vincent",
            "Fournier",
            "Morel",
            "Girard",
            "André",
            "Mercier",
            "Dupont",
            "Lambert",
            "Bonnet",
            "François",
            "Martinez",
            "Legrand",
            "Garnier",
            "Faure",
            "Rousseau",
            "Blanc",
            "Guérin",
            "Muller",
            "Henry",
            "Roussel",
            "Nicolas",
            "Perrin",
            "Morin",
            "Mathieu",
            "Clément",
            "Gauthier",
            "Dumont",
            "Lopez",
            "Fontaine",
            "Chevalier",
            "Robin",
            "Masson",
            "Sanchez",
            "Nguyen",
            "Boyer",
            "Denis",
            "Lemaire",
            "Duval",
            "Joly",
            "Roche",
            "Noël",
            "Meyer",
            "Lucas",
            "Meunier",
            "Marchand",
            "Dufour",
            "Blanchard",
            "Barbier",
            "Brun",
            "Dumas",
            "Brunet",
            "Schmitt",
            "Leroux",
            "Colin",
            "Fernandez",
            "Renard",
            "Arnaud",
            "Caron",
            "Aubert",
            "Giraud",
            "Leclerc",
            "Vidal",
            "Bourgeois",
            "Renaud",
            "Lemoine",
            "Picard",
            "Gaillard",
            "Lacroix",
            "Fabre",
            "Dupuis",
            "Olivier",
            "Da Silva",
            "Hubert",
            "Rivière",
            "Le Gall",
            "Benali",
            "Haddad",
            "Diallo",
            "Traoré",
            "Mendes",
            "Kaya",
            "Tran");

    private static final List<String> PRENOMS_ENFANTS_GARCONS =
            List.of("Gabriel", "Léo", "Raphaël", "Louis", "Jules", "Adam", "Arthur", "Hugo", "Noah", "Maël", "Sacha");
    private static final List<String> PRENOMS_ENFANTS_FILLES =
            List.of("Jade", "Louise", "Emma", "Alice", "Ambre", "Lina", "Rose", "Chloé", "Mia", "Léa", "Inès");
    private static final List<String> PRENOMS_ADULTES_HOMMES = List.of(
            "Thomas",
            "Nicolas",
            "Julien",
            "Maxime",
            "Alexandre",
            "Antoine",
            "Kevin",
            "Mehdi",
            "Sébastien",
            "Romain",
            "Guillaume",
            "Karim",
            "Florian",
            "Mathieu",
            "Yann");
    private static final List<String> PRENOMS_ADULTES_FEMMES = List.of(
            "Camille", "Julie", "Laura", "Sarah", "Marine", "Pauline", "Manon", "Céline", "Nadia", "Aurélie", "Élodie",
            "Émilie", "Sophie", "Anaïs", "Fatima");
    private static final List<String> PRENOMS_SENIORS_HOMMES = List.of(
            "Jean", "Michel", "Philippe", "Alain", "Patrick", "Bernard", "Daniel", "Gérard", "Christian", "Jacques");
    private static final List<String> PRENOMS_SENIORS_FEMMES = List.of(
            "Marie",
            "Monique",
            "Nicole",
            "Françoise",
            "Catherine",
            "Sylvie",
            "Martine",
            "Isabelle",
            "Christine",
            "Brigitte");

    private static final List<String> VOIES = List.of(
            "rue Victor Hugo",
            "avenue Jean Jaurès",
            "rue de la République",
            "boulevard Voltaire",
            "rue des Lilas",
            "allée des Tilleuls",
            "rue Pasteur",
            "chemin des Vignes",
            "impasse des Roses",
            "rue du Moulin",
            "avenue de la Gare",
            "rue des Écoles",
            "place du Marché",
            "rue Jules Ferry",
            "rue de la Paix");
    private static final List<String> COMMUNES = List.of(
            "75011 Paris",
            "75012 Paris",
            "75020 Paris",
            "93100 Montreuil",
            "94300 Vincennes",
            "94120 Fontenay-sous-Bois",
            "93260 Les Lilas",
            "94160 Saint-Mandé",
            "93170 Bagnolet",
            "94130 Nogent-sur-Marne");

    private record Allergene(String substance, Severite severite) {}

    private static final List<Allergene> ALLERGENES = List.of(
            new Allergene("Pénicilline", Severite.SEVERE),
            new Allergene("Pénicilline", Severite.MODEREE),
            new Allergene("Amoxicilline", Severite.MODEREE),
            new Allergene("Latex", Severite.MODEREE),
            new Allergene("Latex", Severite.LEGERE),
            new Allergene("Ibuprofène", Severite.MODEREE),
            new Allergene("Aspirine", Severite.LEGERE),
            new Allergene("Iode", Severite.MODEREE),
            new Allergene("Nickel", Severite.LEGERE),
            new Allergene("Chlorhexidine", Severite.MODEREE),
            new Allergene("Articaïne", Severite.SEVERE));

    /** Allergie à saisir dans le dossier généré. */
    record AllergieGeneree(String substance, Severite severite) {}

    /** Antécédent à saisir, avec sa date de survenue quand elle a un sens. */
    record AntecedentGenere(TypeAntecedent type, String description, LocalDate dateSurvenue) {}

    /** Consentement signé à la date indiquée. */
    record ConsentementGenere(ObjetConsentement objet, LocalDate dateSignature) {}

    /** Un patient et son dossier médical. */
    record PatientGenere(
            DonneesPatient donnees,
            List<AllergieGeneree> allergies,
            List<AntecedentGenere> antecedents,
            List<ConsentementGenere> consentements) {}

    private record Adulte(String nom, String telephone, String courriel, String adresse, int age) {}

    private final Random hasard;
    private final LocalDate aujourdhui;
    private final Set<String> identites = new HashSet<>();
    private final Set<String> telephones = new HashSet<>();
    private final Set<String> courriels = new HashSet<>();

    private GenerateurPatientsDemonstration(long graine, LocalDate aujourdhui) {
        this.hasard = new Random(graine);
        this.aujourdhui = aujourdhui;
    }

    /** Jeu de {@value #NOMBRE_PATIENTS} patients, identique pour une même date de référence. */
    static List<PatientGenere> generer(LocalDate aujourdhui) {
        return new GenerateurPatientsDemonstration(GRAINE, aujourdhui).genererTout();
    }

    private List<PatientGenere> genererTout() {
        List<PatientGenere> resultat = new ArrayList<>(NOMBRE_PATIENTS);
        List<Adulte> parents = new ArrayList<>();
        int adultes = NOMBRE_PATIENTS - NOMBRE_ENFANTS - NOMBRE_SENIORS;
        for (int i = 0; i < NOMBRE_SENIORS; i++) {
            resultat.add(adulte(entre(65, 92), parents));
        }
        for (int i = 0; i < adultes; i++) {
            resultat.add(adulte(entre(18, 64), parents));
        }
        for (int i = 0; i < NOMBRE_ENFANTS; i++) {
            resultat.add(enfant(entre(3, 17), parents));
        }
        return List.copyOf(resultat);
    }

    private PatientGenere adulte(int age, List<Adulte> parents) {
        boolean femme = hasard.nextBoolean();
        boolean senior = age >= 65;
        List<String> prenoms = senior
                ? (femme ? PRENOMS_SENIORS_FEMMES : PRENOMS_SENIORS_HOMMES)
                : (femme ? PRENOMS_ADULTES_FEMMES : PRENOMS_ADULTES_HOMMES);
        String[] identite = identiteUnique(NOMS, prenoms);
        String nom = identite[0];
        String prenom = identite[1];
        LocalDate naissance = naissance(age);
        String telephone = probabilite(0.9) ? telephoneUnique() : null;
        String courriel = probabilite(senior ? 0.4 : 0.75) ? courrielUnique(prenom, nom) : null;
        String adresse = probabilite(0.92) ? adresse() : null;
        if (age >= 28 && age <= 52 && adresse != null) {
            parents.add(new Adulte(nom, telephone, courriel, adresse, age));
        }
        return new PatientGenere(
                new DonneesPatient(nom, prenom, naissance, telephone, courriel, adresse),
                allergies(),
                antecedents(age, femme, naissance),
                consentements(age, naissance));
    }

    /** Un enfant sur deux environ est rattaché à un parent du jeu : même nom, adresse et contact. */
    private PatientGenere enfant(int age, List<Adulte> parents) {
        boolean fille = hasard.nextBoolean();
        List<String> prenoms = fille ? PRENOMS_ENFANTS_FILLES : PRENOMS_ENFANTS_GARCONS;
        List<Adulte> possibles = parents.stream()
                .filter(parent -> parent.age() - age >= 20 && parent.age() - age <= 42)
                .toList();
        LocalDate naissance = naissance(age);
        DonneesPatient donnees;
        if (!possibles.isEmpty() && probabilite(0.55)) {
            Adulte parent = possibles.get(hasard.nextInt(possibles.size()));
            String prenom = identiteUnique(List.of(parent.nom()), prenoms)[1];
            donnees = new DonneesPatient(
                    parent.nom(), prenom, naissance, parent.telephone(), parent.courriel(), parent.adresse());
        } else {
            String[] identite = identiteUnique(NOMS, prenoms);
            String courriel = probabilite(0.6) ? courrielUnique("famille", identite[0]) : null;
            donnees = new DonneesPatient(identite[0], identite[1], naissance, telephoneUnique(), courriel, adresse());
        }
        return new PatientGenere(
                donnees, allergies(), antecedents(age, fille, naissance), consentements(age, naissance));
    }

    private List<AllergieGeneree> allergies() {
        List<AllergieGeneree> allergies = new ArrayList<>();
        if (!probabilite(0.22)) {
            return allergies;
        }
        int nombre = probabilite(0.2) ? 2 : 1;
        Set<String> substances = new HashSet<>();
        while (allergies.size() < nombre) {
            Allergene allergene = choisir(ALLERGENES);
            if (substances.add(allergene.substance())) {
                allergies.add(new AllergieGeneree(allergene.substance(), allergene.severite()));
            }
        }
        return allergies;
    }

    private List<AntecedentGenere> antecedents(int age, boolean femme, LocalDate naissance) {
        List<AntecedentGenere> antecedents = new ArrayList<>();
        if (age < 18) {
            if (probabilite(0.12)) {
                antecedents.add(new AntecedentGenere(TypeAntecedent.MEDICAL, "Asthme, traité à la demande", null));
            }
            if (age >= 6 && probabilite(0.06)) {
                antecedents.add(new AntecedentGenere(
                        TypeAntecedent.CHIRURGICAL, "Amygdalectomie", dateAuxAges(naissance, 4, age - 1)));
            }
            return antecedents;
        }
        if (probabilite(0.1)) {
            antecedents.add(new AntecedentGenere(TypeAntecedent.MEDICAL, "Asthme", null));
        }
        if (age < 65 && probabilite(0.2)) {
            antecedents.add(new AntecedentGenere(
                    TypeAntecedent.AUTRE, "Tabagisme actif, une dizaine de cigarettes par jour", null));
        }
        if (age >= 20 && probabilite(0.25)) {
            antecedents.add(new AntecedentGenere(
                    TypeAntecedent.CHIRURGICAL,
                    "Extraction des dents de sagesse",
                    dateAuxAges(naissance, 17, Math.min(age - 1, 25))));
        }
        if (probabilite(0.07)) {
            antecedents.add(new AntecedentGenere(
                    TypeAntecedent.CHIRURGICAL, "Appendicectomie", dateAuxAges(naissance, 8, age - 1)));
        }
        if (probabilite(0.08)) {
            antecedents.add(
                    new AntecedentGenere(TypeAntecedent.AUTRE, "Bruxisme nocturne, gouttière portée la nuit", null));
        }
        if (age >= 35 && probabilite(femme ? 0.1 : 0.03)) {
            antecedents.add(
                    new AntecedentGenere(TypeAntecedent.TRAITEMENT_EN_COURS, "Hypothyroïdie, lévothyroxine", null));
        }
        if (age >= 50) {
            if (probabilite(age >= 65 ? 0.4 : 0.2)) {
                antecedents.add(new AntecedentGenere(TypeAntecedent.MEDICAL, "Hypertension artérielle", null));
                antecedents.add(
                        new AntecedentGenere(TypeAntecedent.TRAITEMENT_EN_COURS, "Antihypertenseur, amlodipine", null));
            }
            if (probabilite(0.18)) {
                antecedents.add(new AntecedentGenere(TypeAntecedent.MEDICAL, "Diabète de type 2", null));
                antecedents.add(new AntecedentGenere(TypeAntecedent.TRAITEMENT_EN_COURS, "Metformine", null));
            }
        }
        if (age >= 65) {
            if (probabilite(0.18)) {
                antecedents.add(new AntecedentGenere(
                        TypeAntecedent.TRAITEMENT_EN_COURS,
                        "Anticoagulant oral, apixaban, pour une fibrillation atriale",
                        null));
            }
            if (probabilite(femme ? 0.2 : 0.05)) {
                antecedents.add(new AntecedentGenere(
                        TypeAntecedent.TRAITEMENT_EN_COURS, "Ostéoporose, bisphosphonate par voie orale", null));
            }
            if (probabilite(0.1)) {
                antecedents.add(new AntecedentGenere(
                        TypeAntecedent.CHIRURGICAL, "Prothèse totale de hanche", dateAuxAges(naissance, 58, age - 1)));
            }
            if (probabilite(0.06)) {
                antecedents.add(new AntecedentGenere(
                        TypeAntecedent.CHIRURGICAL, "Pontage coronarien", dateAuxAges(naissance, 55, age - 1)));
            }
        }
        return antecedents;
    }

    private List<ConsentementGenere> consentements(int age, LocalDate naissance) {
        List<ConsentementGenere> consentements = new ArrayList<>();
        if (age >= 9 && age <= 16 && probabilite(0.45)) {
            consentements.add(new ConsentementGenere(ObjetConsentement.ORTHODONTIE, signature(naissance)));
        }
        if (age >= 18 && probabilite(0.5)) {
            consentements.add(new ConsentementGenere(ObjetConsentement.SOINS_CONSERVATEURS, signature(naissance)));
        }
        if (age >= 40 && probabilite(0.12)) {
            LocalDate date = signature(naissance);
            consentements.add(new ConsentementGenere(ObjetConsentement.IMPLANTOLOGIE, date));
            consentements.add(new ConsentementGenere(ObjetConsentement.ANESTHESIE, date));
        } else if (age >= 16 && probabilite(0.08)) {
            LocalDate date = signature(naissance);
            consentements.add(new ConsentementGenere(ObjetConsentement.CHIRURGIE, date));
            consentements.add(new ConsentementGenere(ObjetConsentement.ANESTHESIE, date));
        }
        return consentements;
    }

    /** Nom et prénom jamais repris deux fois dans le jeu. */
    private String[] identiteUnique(List<String> noms, List<String> prenoms) {
        for (int essai = 0; essai < 200; essai++) {
            String nom = choisir(noms);
            String prenom = choisir(prenoms);
            if (identites.add(nom + "|" + prenom)) {
                return new String[] {nom, prenom};
            }
        }
        throw new IllegalStateException("Listes de noms trop courtes pour un jeu sans doublon");
    }

    private LocalDate naissance(int age) {
        return aujourdhui.minusYears(age).minusDays(1 + hasard.nextInt(364));
    }

    /** Date entre deux âges du patient, jamais dans le futur. */
    private LocalDate dateAuxAges(LocalDate naissance, int ageMinimal, int ageMaximal) {
        int ageRetenu = ageMaximal <= ageMinimal ? ageMinimal : entre(ageMinimal, ageMaximal);
        LocalDate date = naissance.plusYears(ageRetenu).plusDays(hasard.nextInt(365));
        return date.isAfter(aujourdhui) ? aujourdhui.minusMonths(1) : date;
    }

    /** Signature dans les deux dernières années, après la naissance. */
    private LocalDate signature(LocalDate naissance) {
        LocalDate date = aujourdhui.minusDays(7 + hasard.nextInt(720));
        return date.isBefore(naissance) ? aujourdhui : date;
    }

    private String telephoneUnique() {
        while (true) {
            String telephone = "%s %02d %02d".formatted(PREFIXE_TELEPHONE, hasard.nextInt(100), hasard.nextInt(100));
            if (telephones.add(telephone)) {
                return telephone;
            }
        }
    }

    private String courrielUnique(String prenom, String nom) {
        String base = ascii(prenom) + "." + ascii(nom);
        String courriel = base + "@example.test";
        int suffixe = 2;
        while (!courriels.add(courriel)) {
            courriel = base + suffixe++ + "@example.test";
        }
        return courriel;
    }

    private String adresse() {
        return "%d %s, %s".formatted(1 + hasard.nextInt(120), choisir(VOIES), choisir(COMMUNES));
    }

    private static String ascii(String texte) {
        return Normalizer.normalize(texte, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "");
    }

    private boolean probabilite(double seuil) {
        return hasard.nextDouble() < seuil;
    }

    private int entre(int minimum, int maximum) {
        return minimum + hasard.nextInt(maximum - minimum + 1);
    }

    private <T> T choisir(List<T> valeurs) {
        return valeurs.get(hasard.nextInt(valeurs.size()));
    }
}
