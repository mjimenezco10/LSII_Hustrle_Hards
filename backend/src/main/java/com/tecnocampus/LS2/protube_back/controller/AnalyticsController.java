package com.tecnocampus.LS2.protube_back.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.tecnocampus.LS2.protube_back.controller.dto.AnalyticsResponse;
import com.tecnocampus.LS2.protube_back.services.AnalyticsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Analytics", description = "US-11: views, comments, ratings and favourites of my videos")
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    /**
     * US-11: analytics of the videos of the logged-in user. It takes no user id on purpose: the user always comes
     * from the token, so nobody can ask for the analytics of someone else. Answers 200 (with zeros and empty lists
     * for a user without videos) and 401 without a valid token.
     */
    @Operation(summary = "Analytics of my videos",
            description = "Views, comments, comment likes, ratings and favourites of the videos of the logged-in "
                    + "user, always taken from the token. The average rating of a video without ratings is null. A user "
                    + "without videos gets zeros and empty lists.")
    @ApiResponse(responseCode = "200", description = "Analytics of the user")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @GetMapping
    public ResponseEntity<AnalyticsResponse> getMyAnalytics(Authentication authentication) {
        return ResponseEntity.ok(analyticsService.getAnalytics(authentication.getName()));
    }
}
