package com.tecnocampus.LS2.protube_back.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.tecnocampus.LS2.protube_back.controller.dto.FavouriteResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.PageResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.VideoSummaryResponse;
import com.tecnocampus.LS2.protube_back.services.FavouriteService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-12: favourite videos of the logged-in user. Every route answers 401 without a valid token (see SecurityConfig).
 */
@RestController
@Tag(name = "Favourites", description = "US-12: videos saved as favourites by the logged-in user")
@RequestMapping("/api/favourites")
public class FavouritesController {

    private final FavouriteService favouriteService;

    public FavouritesController(FavouriteService favouriteService) {
        this.favouriteService = favouriteService;
    }

    /**
     * Paginated favourite videos, last saved first. Invalid {@code page} or {@code size} answer 400.
     */
    @Operation(summary = "List my favourites", description = "Paginated favourite videos, last saved first.")
    @ApiResponse(responseCode = "200", description = "Page of favourite videos")
    @ApiResponse(responseCode = "400", description = "Invalid page or size")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @GetMapping
    public ResponseEntity<PageResponse<VideoSummaryResponse>> getFavourites(
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "{validation.page.min}") int page,
            @RequestParam(defaultValue = "12")
            @Min(value = 1, message = "{validation.size.range}")
            @Max(value = 50, message = "{validation.size.range}") int size,
            Authentication authentication) {
        return ResponseEntity.ok(favouriteService.getFavourites(authentication.getName(), page, size));
    }

    /**
     * Whether the video is a favourite. Answers 404 if the video does not exist.
     */
    @Operation(summary = "Is it a favourite?", description = "Whether the video is a favourite of the logged-in user.")
    @ApiResponse(responseCode = "200", description = "Favourite state")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @ApiResponse(responseCode = "404", description = "The video does not exist")
    @GetMapping("/{videoId}")
    public ResponseEntity<FavouriteResponse> getFavourite(@PathVariable Long videoId, Authentication authentication) {
        return ResponseEntity.ok(favouriteService.isFavourite(authentication.getName(), videoId));
    }

    /**
     * Saves the video as favourite (idempotent). Answers 404 if the video does not exist.
     */
    @Operation(summary = "Add a favourite", description = "Saves the video as favourite (idempotent).")
    @ApiResponse(responseCode = "200", description = "Favourite state")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @ApiResponse(responseCode = "404", description = "The video does not exist")
    @PutMapping("/{videoId}")
    public ResponseEntity<FavouriteResponse> addFavourite(@PathVariable Long videoId, Authentication authentication) {
        return ResponseEntity.ok(favouriteService.addFavourite(authentication.getName(), videoId));
    }

    /**
     * Removes the video from the favourites (idempotent). Answers 404 if the video does not exist.
     */
    @Operation(summary = "Remove a favourite", description = "Removes the video from the favourites (idempotent).")
    @ApiResponse(responseCode = "200", description = "Favourite state")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @ApiResponse(responseCode = "404", description = "The video does not exist")
    @DeleteMapping("/{videoId}")
    public ResponseEntity<FavouriteResponse> removeFavourite(@PathVariable Long videoId,
                                                             Authentication authentication) {
        return ResponseEntity.ok(favouriteService.removeFavourite(authentication.getName(), videoId));
    }
}
