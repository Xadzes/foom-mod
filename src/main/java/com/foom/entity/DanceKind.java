package com.foom.entity;

public enum DanceKind {
    NONE, FIGURE_EIGHT, DISCO, THE_WORM, CONGA;

    static DanceKind fromId(int id) {
        return switch (id) {
            case 1 -> FIGURE_EIGHT;
            case 2 -> DISCO;
            case 3 -> THE_WORM;
            case 4 -> CONGA;
            default -> NONE;
        };
    }
}
