package org.sebas.magnetplay.model;

import java.text.Normalizer;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the name of an episode's torrent says, e.g. "Breaking.Bad.2008.S01E03.1080p.WEB.h264-GRP".
 *
 * @param year the year written after the show's name, or null. It can be the year the show
 *             started ("Doctor Who 2005") or the year of the season ("MasterChef Italia 2026").
 */
public record EpisodeTitle(String show, String year, int season, int episode, String quality, String codec) {

    // Not a range ("S01E01-E08", "S01E01-13", "S01E01E02"): the player can only play one file of a torrent.
    private static final Pattern EPISODE = Pattern.compile(
            "^(.+?) S(\\d{1,2}) ?E(\\d{1,3})\\b(?! ?- ?E\\d| E\\d|-\\d{1,3}\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern YEAR_AT_END = Pattern.compile("^(.+) ((?:19|20)\\d{2})$");
    private static final Pattern QUALITY = Pattern.compile("\\b(2160|1080|720|576|480)p\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern X265 = Pattern.compile("\\b([xh] ?265|hevc)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern X264 = Pattern.compile("\\b([xh] ?264|avc)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern AV1 = Pattern.compile("\\bav1\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern XVID = Pattern.compile("\\b(xvid|divx)\\b", Pattern.CASE_INSENSITIVE);

    /** Empty when the torrent isn't a single episode: season packs, sports, daily shows... */
    public static Optional<EpisodeTitle> parse(String torrentName) {
        if (torrentName == null) return Optional.empty();

        String title = torrentName.trim()
                .replaceFirst("(?i)^www\\.\\S+[\\s-]*", "")   // "www.site.org - Show S01E01"
                .replaceFirst("^(\\[[^]]*]\\s*)+", "")          // "[Group] Show S01E01"
                .replaceAll("[()\\[\\]{}._\\s]+", " ")
                .trim();

        Matcher episode = EPISODE.matcher(title);
        if (!episode.find()) return Optional.empty();

        String show = episode.group(1).replaceFirst("[\\s-]+$", "");
        String year = null;
        Matcher yearAtEnd = YEAR_AT_END.matcher(show);
        if (yearAtEnd.find()) {
            show = yearAtEnd.group(1).replaceFirst("[\\s-]+$", "");
            year = yearAtEnd.group(2);
        }
        if (key(show).isEmpty()) return Optional.empty();

        Matcher quality = QUALITY.matcher(title);
        return Optional.of(new EpisodeTitle(show, year,
                Integer.parseInt(episode.group(2)), Integer.parseInt(episode.group(3)),
                quality.find() ? quality.group(1) + "p" : null, codec(title)));
    }

    /** The show's identity among torrents. Keeps the year, as it can tell two shows apart. */
    public String showKey() {
        return key(year == null ? show : show + year);
    }

    /** Only letters and digits, so "Marvel's Agents of S.H.I.E.L.D." equals "Marvels Agents of SHIELD". */
    public static String key(String name) {
        if (name == null) return "";
        return Normalizer.normalize(name.replace("&", "and"), Normalizer.Form.NFKD)
                .replaceAll("[^\\p{L}\\p{N}]", "")
                .toLowerCase();
    }

    private static String codec(String title) {
        if (X265.matcher(title).find()) return "x265";
        if (X264.matcher(title).find()) return "x264";
        if (AV1.matcher(title).find()) return "av1";
        if (XVID.matcher(title).find()) return "xvid";
        return null;
    }
}
