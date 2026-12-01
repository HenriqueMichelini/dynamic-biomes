package io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain;

public final class InvalidSeasonProfileException extends IllegalArgumentException {
    public InvalidSeasonProfileException(String message) {
        super(message);
    }

    public InvalidSeasonProfileException(String message, Throwable cause) {
        super(message, cause);
    }
}
