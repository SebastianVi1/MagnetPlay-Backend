package org.sebas.magnetplay.dto;

import lombok.Data;

@Data
public class TvEpisodeDto {

    private Long id;
    private int season;
    private int episode;
    private String name;
    private String tmdbStillUrl;
    private String magnetUri;
    private String hash;
    private String quality;
    private String codec;
    private String size;
    private int seeders;
    private String date;

}
