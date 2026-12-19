package org.sebas.magnetplay.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

public class EpisodeTitleTest {

    // names as the sites write them
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "Dexter.Resurrection.S02E08.Rule.Number.One.1080p.PMTP.WEB-DL.H264-TBK, Dexter Resurrection, -, 2, 8, 1080p, x264",
            "Boston Blue S02E08 720p HEVC x265-MeGusta EZTV, Boston Blue, -, 2, 8, 720p, x265",
            "Boston Blue S02E08 Chaos 720p AMZN WEB-DL DDP5 1 H 264-RAWR, Boston Blue, -, 2, 8, 720p, x264",
            "Fire Country S05E08 XviD-AFG, Fire Country, -, 5, 8, -, xvid",
            "Breaking Bad (2008) S01E03 1080p, Breaking Bad, 2008, 1, 3, 1080p, -",
            "MasterChef Italia 2026 S16E04 1080p H264, MasterChef Italia, 2026, 16, 4, 1080p, x264",
            "[Group] P-Valley - S03E04 (480p), P-Valley, -, 3, 4, 480p, -",
            "www.Site.org - Severance S02E01-1080p, Severance, -, 2, 1, 1080p, -",
            "1923 S01E02 1080p, 1923, -, 1, 2, 1080p, -",
    })
    void readsSingleEpisodes(String name, String show, String year, int season, int episode, String quality, String codec) {
        assertThat(EpisodeTitle.parse(name))
                .contains(new EpisodeTitle(show, year, season, episode, quality, codec));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Breaking Bad (2008) Season 1-5 S01-S05 (1080p BluRay x265 HEVC",
            "Breaking Bad S03E01-13 1080p NF WEB-DL",
            "Homestead: The Series (2026) WEB-DL [H.264/1080p] S02E01-E08 RuDub",
            "Severance S02E01E02 1080p",
            "Severance S02E01 - E04 1080p",
            "The.Hunting.Wives.S02.WEB.H264-RBB",
            "WWE Main Event 17th Dec 2026 1080p WEBRip h264-TJ",
            "S01E01 1080p",
    })
    void ignoresEverythingElse(String name) {
        assertThat(EpisodeTitle.parse(name)).isEmpty();
    }

    @Test
    void theSameShowHasTheSameKey() {
        assertThat(EpisodeTitle.key("Marvel's Agents of S.H.I.E.L.D.")).isEqualTo(EpisodeTitle.key("Marvels Agents of SHIELD"));
        assertThat(EpisodeTitle.key("Pokémon & Friends")).isEqualTo("pokemonandfriends");
        assertThat(EpisodeTitle.parse("Doctor Who 2005 S01E01").orElseThrow().showKey()).isEqualTo("doctorwho2005");
    }
}
