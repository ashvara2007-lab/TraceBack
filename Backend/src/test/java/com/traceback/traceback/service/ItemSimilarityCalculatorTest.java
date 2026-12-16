package com.traceback.traceback.service;

import com.traceback.traceback.model.CampusLocation;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemCategory;
import com.traceback.traceback.model.LostReport;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class ItemSimilarityCalculatorTest {

    private final ItemSimilarityCalculator calculator = new ItemSimilarityCalculator();

    @Test
    void matchesSynonymsTyposAndCompoundPhrasesAcrossLostAndFound() {
        LostReport lost = new LostReport();
        lost.setTitle("OnePlus Wireless Earphones");
        lost.setDescription("Black wireless audio earphones with red power button.");
        lost.setBrand("OnePlus");
        lost.setDistinguishingFeatures("Tiny scratch near USB-C port");
        lost.setCategory(ItemCategory.ELECTRONICS);
        lost.setLocation(CampusLocation.LIBRARY.name());
        lost.setLostDate(LocalDateTime.of(2026, 12, 10, 10, 0));

        FoundItem found = new FoundItem();
        found.setTitle("One Plus Wireles Neckband");
        found.setDescription("Black wireles neckband, crimson button near power control.");
        found.setBrand("OnePlus");
        found.setCategory(ItemCategory.ELECTRONICS);
        found.setLocation(CampusLocation.LIBRARY.name());
        found.setFoundDate(LocalDateTime.of(2026, 12, 11, 14, 0));

        ItemSimilarityCalculator.MatchScoreResult result = calculator.score(lost, found);

        assertThat(result).isNotNull();
        assertThat(result.getScore()).isGreaterThanOrEqualTo(75);
        assertThat(result.getConfidenceLevel()).isIn("MEDIUM", "HIGH");
        assertThat(result.getExplanation()).contains("Name match");
    }

    @Test
    void rejectsOutOfDateWindowOrDissimilarItems() {
        LostReport lost = new LostReport();
        lost.setTitle("OnePlus Wireless Earphones");
        lost.setDescription("Matte black earbuds in charging case.");
        lost.setCategory(ItemCategory.ELECTRONICS);
        lost.setLocation(CampusLocation.LIBRARY.name());
        lost.setLostDate(LocalDateTime.of(2026, 12, 1, 10, 0));

        FoundItem tooOld = new FoundItem();
        tooOld.setTitle("OnePlus Wireless Earphones");
        tooOld.setDescription("Matte black earbuds in charging case.");
        tooOld.setCategory(ItemCategory.ELECTRONICS);
        tooOld.setLocation(CampusLocation.LIBRARY.name());
        tooOld.setFoundDate(LocalDateTime.of(2026, 12, 20, 10, 0));

        FoundItem unrelated = new FoundItem();
        unrelated.setTitle("Steel Water Bottle");
        unrelated.setDescription("Blue insulated flask near sports ground.");
        unrelated.setCategory(ItemCategory.WATER_BOTTLES);
        unrelated.setLocation(CampusLocation.SPORTS_GROUND.name());
        unrelated.setFoundDate(LocalDateTime.of(2026, 12, 2, 10, 0));

        assertThat(calculator.score(lost, tooOld)).isNull();
        assertThat(calculator.score(lost, unrelated)).isNull();
    }

    @Test
    void preparedBatchScoringMatchesDirectScoring() {
        LostReport lost = new LostReport();
        lost.setTitle("Casio Scientific Calculator");
        lost.setDescription("Black Casio fx-991EX calculator with name sticker");
        lost.setBrand("Casio");
        lost.setCategory(ItemCategory.ELECTRONICS);
        lost.setLocation(CampusLocation.CLASSROOMS.name());
        lost.setLostDate(LocalDateTime.of(2026, 12, 10, 9, 0));

        FoundItem found = new FoundItem();
        found.setTitle("Casio Calculator");
        found.setDescription("Black Casio scientific calculator found on desk");
        found.setBrand("Casio");
        found.setCategory(ItemCategory.ELECTRONICS);
        found.setLocation(CampusLocation.CLASSROOMS.name());
        found.setFoundDate(LocalDateTime.of(2026, 12, 10, 15, 0));

        var direct = calculator.score(lost, found);
        var prepared = calculator.score(calculator.prepare(lost), calculator.prepare(found));

        assertThat(direct).isNotNull();
        assertThat(prepared).isNotNull();
        assertThat(prepared.getScore()).isEqualTo(direct.getScore());
        assertThat(prepared.getConfidenceLevel()).isEqualTo(direct.getConfidenceLevel());
    }
}
