package com.koinonia.newcomers;

import java.util.Map;

/** Public API of the newcomers module: how many people are looked after, without saying who. */
public interface NewcomerFigures {
    Count today();

    /**
     * @param arrived   those who asked for company, or were written by the team, in the last {@code days}
     * @param waiting   nobody accompanies them yet
     * @param silent    someone accompanies them and has not talked with them yet
     * @param talked    someone accompanies them and talked with them
     * @param interests what they would like. The same person may want several things
     */
    record Count(int days, int arrived, int waiting, int silent, int talked, Map<String, Integer> interests) {
    }
}
