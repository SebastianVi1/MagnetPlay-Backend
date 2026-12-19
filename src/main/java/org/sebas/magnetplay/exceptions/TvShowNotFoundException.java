package org.sebas.magnetplay.exceptions;

public class TvShowNotFoundException extends RuntimeException {
    public TvShowNotFoundException(String message) {
        super(message);
    }
}
