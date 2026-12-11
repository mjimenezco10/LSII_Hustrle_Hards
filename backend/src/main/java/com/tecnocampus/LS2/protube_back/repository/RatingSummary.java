package com.tecnocampus.LS2.protube_back.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Average score and number of ratings of one video, calculated by the database. {@code average} is null when the
 * video has no ratings.
 */
public record RatingSummary(Double average, long count) {

    /**
     * The average as it is shown everywhere, with one decimal (4.4666 -> 4.5); null (no ratings) stays null.
     */
    public Double roundedAverage() {
        return average == null ? null : BigDecimal.valueOf(average).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
