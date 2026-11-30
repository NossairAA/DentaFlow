package fr.dentaflow.commun;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class IdentifiantsTest {

    @Test
    void genereDesUuidVersion7() {
        assertThat(Identifiants.nouveau().version()).isEqualTo(7);
    }

    @Test
    void genereDesIdentifiantsUniquesEtCroissants() {
        List<UUID> identifiants =
                Stream.generate(Identifiants::nouveau).limit(10_000).toList();

        assertThat(identifiants).doesNotHaveDuplicates();
        assertThat(identifiants.stream().map(UUID::toString).toList()).isSorted();
    }
}
