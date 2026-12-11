package com.tecnocampus.LS2.protube_back.controller.dto;

import com.tecnocampus.LS2.protube_back.repository.RatingSummary;
import com.tecnocampus.LS2.protube_back.repository.VideoStatistics;

import java.time.Instant;

/**
 * Analytics of one of my videos (US-11). {@code thumbnailUrl} is a path under {@code /media}. {@code commentLikes} is
 * the sum of the likes of its comments. {@code averageRating} has one decimal and is null when nobody has rated the
 * video, so no fake average is shown; {@code favourites} is how many users have it saved now.
 */
public record VideoAnalyticsResponse(Long id, String title, String thumbnailUrl, Instant publishedAt, long views,
                                     long authenticatedViews, long anonymousViews, long comments, long commentLikes,
                                     Double averageRating, long ratings, long favourites) {

    public static VideoAnalyticsResponse from(VideoStatistics statistics) {
        return new VideoAnalyticsResponse(statistics.id(), statistics.title(), "/media/" + statistics.thumbnailFile(),
                statistics.publishedAt(), statistics.views(), statistics.authenticatedViews(),
                statistics.views() - statistics.authenticatedViews(), statistics.comments(),
                statistics.commentLikes(),
                new RatingSummary(statistics.averageRating(), statistics.ratings()).roundedAverage(),
                statistics.ratings(), statistics.favourites());
    }
}
