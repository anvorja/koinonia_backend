package com.koinonia.assistant.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Arrays;
import java.util.Random;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class PaceTest {
    private final Random random = new Random(5);
    private final Pace pace = new Pace(random);

    @Test
    void beforeAnyCompanyAnswersItTakesAboutASecond() {
        assertThat(pace.like()).isBetween(Duration.ofMillis(900), Duration.ofMillis(1400));
    }

    /** What someone sees who measures a thousand answers of each. */
    @Test
    void theTimesOfBothLookTheSame() {
        final long[] company = LongStream.generate(() -> 800 + (long) Math.abs(random.nextGaussian() * 600))
                .limit(1000).toArray();
        final long[] ready = new long[company.length];
        for (int each = 0; each < company.length; each++) {
            pace.learn(Duration.ofMillis(company[each]));
            ready[each] = pace.like().toMillis();
        }
        assertThat(average(ready)).isBetween(average(company) * 0.93, average(company) * 1.07);
        Arrays.sort(company);
        Arrays.sort(ready);
        for (final int part : new int[] {100, 250, 500, 750, 900}) {
            assertThat((double) ready[part]).isBetween(company[part] * 0.88, company[part] * 1.12);
        }
    }

    @Test
    void nobodyWaitsForeverBecauseACompanyWasSlow() {
        pace.learn(Duration.ofSeconds(30));
        assertThat(pace.like()).isLessThanOrEqualTo(Duration.ofSeconds(4));
        assertThat(Pace.least()).isLessThan(Duration.ofSeconds(1));
    }

    private static double average(long[] all) {
        return LongStream.of(all).average().orElseThrow();
    }
}
