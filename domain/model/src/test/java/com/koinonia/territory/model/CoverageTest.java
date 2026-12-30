package com.koinonia.territory.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.shared.Headcount;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CoverageTest {
    private static final CityMap CITY = CityMap.load();
    private static final Area AREA = new Area("0304", "San Antonio", "San Antonio", Area.Kind.BARRIO, "03", Set.of());

    @Test
    void theOfficialMapIsWhole() {
        assertThat(CITY.areas()).hasSize(357).extracting(Area::code).doesNotHaveDuplicates();
        assertThat(CITY.areas()).extracting(Area::label).doesNotHaveDuplicates()
                .contains("Los Andes (comuna 5)", "Los Andes (corregimiento)");
        // Touching goes both ways, and nobody touches themselves.
        assertThat(CITY.areas()).allSatisfy(area -> assertThat(area.near()).isNotEmpty().doesNotContain(area.code())
                .allSatisfy(near -> assertThat(CITY.find(near).orElseThrow().near()).contains(area.code())));
    }

    @ParameterizedTest
    @CsvSource({"3.4475,-76.5405,San Antonio", "3.3639,-76.5316,Urbanización Ciudad Jardín"})
    void aPlaceIsAlwaysInTheSameArea(double latitude, double longitude, String name) {
        assertThat(CITY.at(latitude, longitude)).map(Area::name).contains(name);
        assertThat(CITY.at(latitude, longitude)).isEqualTo(CityMap.load().at(latitude, longitude));
    }

    @Test
    void outsideTheCityThereIsNoArea() {
        assertThat(CITY.at(3.2612, -76.5389)).isEmpty();
        assertThat(CITY.at(0, 0)).isEmpty();
        assertThat(CityMap.isOutside("Jamundí, Terranova")).isTrue();
        assertThat(CityMap.isOutside("San Antonio")).isFalse();
        assertThat(CityMap.isOutside(null)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"san antonio,San Antonio", "  BARRIO San  Antonio ,San Antonio",
        "ciudad jardin,Urbanización Ciudad Jardín", "Los Andes (comuna 5),Los Andes"})
    void whatPeopleWriteIsUnderstood(String written, String name) {
        assertThat(CITY.named(written)).map(Area::name).contains(name);
    }

    @Test
    void whatIsNotClearIsNotGuessed() {
        assertThat(CITY.named("Los Andes")).isEmpty();
        assertThat(CITY.named("por la iglesia")).isEmpty();
        assertThat(CITY.named("")).isEmpty();
        assertThat(CITY.named(null)).isEmpty();
        assertThat(CITY.find("nada")).isEmpty();
    }

    @Test
    void fewPeopleAreNeverPointedAt() {
        assertThat(Headcount.of(0).number()).isZero();
        assertThat(Headcount.of(1).number()).isNull();
        assertThat(Headcount.of(4).number()).isNull();
        assertThat(Headcount.of(5).number()).isEqualTo(5);
        assertThat(Headcount.total(List.of(20, 0)).number()).isEqualTo(20);
        // 22 would tell that the other area has two.
        assertThat(Headcount.total(List.of(20, 2)).number()).isNull();
        assertThat(Headcount.total(List.of(20, 2, 3)).number()).isEqualTo(25);
    }

    /** GEO-06: fifteen people and nothing for them raises the flag; places nearby take it away. */
    @ParameterizedTest
    @CsvSource({"15,0,0,NEEDS_GROUP", "14,0,0,FEW", "15,5,9,NEEDS_GROUP", "15,5,10,COVERED", "15,0,15,COVERED"})
    void aGroupIsMissingOnlyWithoutPlacesThereOrNearby(int interested, int free, int near, Coverage.State state) {
        assertThat(Coverage.of(AREA, interested, 1, free, near, 15).state()).isEqualTo(state);
    }

    @Test
    void theFlagNeverTellsAHiddenNumber() {
        assertThat(Coverage.of(AREA, 4, 0, 0, 0, 1).state()).isEqualTo(Coverage.State.FEW);
        assertThat(Coverage.of(AREA, 5, 0, 0, 0, 1).state()).isEqualTo(Coverage.State.NEEDS_GROUP);
    }
}
