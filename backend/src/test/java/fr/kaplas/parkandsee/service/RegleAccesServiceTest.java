package fr.kaplas.parkandsee.service;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Plage horaire d'une règle d'accès : début inclus, fin exclue, plage qui passe minuit. */
class RegleAccesServiceTest {

    private static final LocalTime HUIT = LocalTime.of(8, 0);
    private static final LocalTime VINGT = LocalTime.of(20, 0);

    @Test
    void leDebutEstInclusEtLaFinExclue() {
        assertThat(RegleAccesService.dansLaPlage(HUIT, HUIT, VINGT)).isTrue();
        assertThat(RegleAccesService.dansLaPlage(LocalTime.of(19, 59), HUIT, VINGT)).isTrue();
        assertThat(RegleAccesService.dansLaPlage(VINGT, HUIT, VINGT)).isFalse();
        assertThat(RegleAccesService.dansLaPlage(LocalTime.of(7, 59), HUIT, VINGT)).isFalse();
    }

    @Test
    void unePlageQuiPasseMinuit() {
        LocalTime vingtDeux = LocalTime.of(22, 0);
        LocalTime six = LocalTime.of(6, 0);
        assertThat(RegleAccesService.dansLaPlage(LocalTime.of(23, 30), vingtDeux, six)).isTrue();
        assertThat(RegleAccesService.dansLaPlage(LocalTime.of(5, 59), vingtDeux, six)).isTrue();
        assertThat(RegleAccesService.dansLaPlage(six, vingtDeux, six)).isFalse();
        assertThat(RegleAccesService.dansLaPlage(LocalTime.NOON, vingtDeux, six)).isFalse();
    }

    @Test
    void uneBorneAbsenteNeLimitePas() {
        assertThat(RegleAccesService.dansLaPlage(LocalTime.of(3, 0), null, null)).isTrue();
        assertThat(RegleAccesService.dansLaPlage(LocalTime.of(3, 0), HUIT, null)).isFalse();
        assertThat(RegleAccesService.dansLaPlage(HUIT, HUIT, null)).isTrue();
        assertThat(RegleAccesService.dansLaPlage(LocalTime.of(19, 0), null, VINGT)).isTrue();
        assertThat(RegleAccesService.dansLaPlage(VINGT, null, VINGT)).isFalse();
    }
}
