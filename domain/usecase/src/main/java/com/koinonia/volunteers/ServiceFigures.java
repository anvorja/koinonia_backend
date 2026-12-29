package com.koinonia.volunteers;

/** Public API of the volunteers module: what is needed, without saying who offered themselves. */
public interface ServiceFigures {
    Count open();

    /**
     * Only services that take people today.
     *
     * @param free  places that nobody has, as the community sees them
     * @param empty services without anyone who serves or offered themselves
     * @param asked offers that wait for an answer
     */
    record Count(int services, int free, int empty, int asked) {
    }
}
