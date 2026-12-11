package com.tecnocampus.LS2.protube_back.repository;

import com.tecnocampus.LS2.protube_back.domain.Video;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Search of US-08, a custom fragment of {@link VideoRepository}: the query depends on the number of words typed, so
 * it cannot be a fixed {@code @Query}. Implemented by {@link VideoSearchRepositoryImpl}.
 */
public interface VideoSearchRepository {

    /**
     * Videos where <b>every</b> word appears (case-insensitive, as part of a word too) in the title, a tag, the author,
     * the category or the description, most relevant first.
     *
     * @param phrase the whole search text, trimmed, with {@code %}, {@code _} and {@code \} escaped
     * @param words  the words of the text (at least one), escaped the same way
     */
    Page<Video> search(String phrase, List<String> words, Pageable pageable);
}
