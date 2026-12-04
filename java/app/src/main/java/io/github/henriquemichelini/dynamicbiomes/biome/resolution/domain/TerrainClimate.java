package io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain;

import java.util.Objects;
import java.util.OptionalInt;

public record TerrainClimate(int y, int seaLevel, State state, OptionalInt burialDepth) {
    public static final int MINIMUM_BURIAL_DEPTH = 12;
    public static final int SUBSTANTIAL_COVER_HEIGHT = 8;

    private static final double ELEVATION_COOLING_PER_BLOCK = 0.0015;
    private static final double MAX_ELEVATION_COOLING = 0.18;
    private static final double FULL_CAVE_ADJUSTMENT_DEPTH = 128.0;
    private static final double MAX_CAVE_WARMING = 0.30;
    private static final double MAX_CAVE_HUMIDITY = 0.32;

    public enum State {
        OPEN, SHELTERED, CAVE, PENDING, UNKNOWN
    }

    public TerrainClimate {
        Objects.requireNonNull(state);
        Objects.requireNonNull(burialDepth);
        if (burialDepth.isPresent() && burialDepth.getAsInt() <= 0) {
            throw new IllegalArgumentException("Burial depth must be positive");
        }
        if ((state == State.SHELTERED || state == State.CAVE || state == State.PENDING) != burialDepth.isPresent()) {
            throw new IllegalArgumentException("Only covered terrain can report burial depth");
        }
    }

    public long elevation() {
        return (long) y - seaLevel;
    }

    public boolean resolved() {
        return state != State.PENDING && state != State.UNKNOWN;
    }

    public double temperatureAdjustment() {
        double elevationCooling = Math.min(MAX_ELEVATION_COOLING, Math.max(0, elevation()) * ELEVATION_COOLING_PER_BLOCK);
        return switch (state) {
            case OPEN, SHELTERED -> 0.0 - elevationCooling;
            case CAVE -> caveDepthFactor() * MAX_CAVE_WARMING - elevationCooling;
            case PENDING, UNKNOWN -> 0.0;
        };
    }

    public double humidityAdjustment() {
        return state == State.CAVE ? caveDepthFactor() * MAX_CAVE_HUMIDITY : 0.0;
    }

    private double caveDepthFactor() {
        return Math.clamp(-elevation() / FULL_CAVE_ADJUSTMENT_DEPTH, 0.0, 1.0);
    }
}
