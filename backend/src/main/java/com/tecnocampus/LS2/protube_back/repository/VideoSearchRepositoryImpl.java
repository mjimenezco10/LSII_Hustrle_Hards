package com.tecnocampus.LS2.protube_back.repository;

import com.tecnocampus.LS2.protube_back.domain.Video;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Builds the JPQL of {@link VideoSearchRepository#search} with one condition per word. The words are always bound as
 * parameters ({@code :w0}, {@code :w1}...), never concatenated into the query.
 * <p>
 * Ranking, most relevant first:
 * <ol>
 *     <li>how the title matches the whole text: exact title, title starting with it, title containing it, or none;</li>
 *     <li>then the sum, over the words, of the best field each word was found in: title (0), tag (1), author (2),
 *     category (3) or description (4). A video with every word in its title or tags comes before one that only
 *     mentions them in the description;</li>
 *     <li>ties are broken newest first.</li>
 * </ol>
 * {@code ilike} is Hibernate's case-insensitive {@code like}. The category is compared by its stored name
 * ({@code PETS_AND_ANIMALS}), so "pets" or "animals" find it.
 */
class VideoSearchRepositoryImpl implements VideoSearchRepository {

    private static final String LIKE = " ILIKE %s ESCAPE '\\'";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<Video> search(String phrase, List<String> words, Pageable pageable) {
        if (words.isEmpty()) {
            throw new IllegalArgumentException("The search needs at least one word");
        }
        String where = IntStream.range(0, words.size())
                .mapToObj(i -> "(" + anyField(":w" + i) + ")")
                .collect(Collectors.joining(" AND ", " WHERE ", ""));
        String wordScore = IntStream.range(0, words.size())
                .mapToObj(i -> bestField(":w" + i))
                .collect(Collectors.joining(" + "));

        TypedQuery<Video> query = entityManager.createQuery("SELECT v FROM Video v" + where + """
                 ORDER BY
                    CASE
                        WHEN v.title ILIKE :exact ESCAPE '\\' THEN 0
                        WHEN v.title ILIKE :prefix ESCAPE '\\' THEN 1
                        WHEN v.title ILIKE :contains ESCAPE '\\' THEN 2
                        ELSE 3
                    END,
                """ + wordScore + """
                ,
                    v.publishedAt DESC,
                    v.id DESC
                """, Video.class)
                .setParameter("exact", phrase)
                .setParameter("prefix", phrase + "%")
                .setParameter("contains", "%" + phrase + "%");
        bindWords(query, words);
        query.setFirstResult((int) pageable.getOffset());
        query.setMaxResults(pageable.getPageSize());

        return PageableExecutionUtils.getPage(query.getResultList(), pageable, () -> {
            TypedQuery<Long> count = entityManager.createQuery("SELECT count(v) FROM Video v" + where, Long.class);
            bindWords(count, words);
            return count.getSingleResult();
        });
    }

    private static void bindWords(TypedQuery<?> query, List<String> words) {
        for (int i = 0; i < words.size(); i++) {
            query.setParameter("w" + i, "%" + words.get(i) + "%");
        }
    }

    private static String anyField(String pattern) {
        return "v.title" + LIKE.formatted(pattern)
                + " OR " + inTags(pattern)
                + " OR v.author" + LIKE.formatted(pattern)
                + " OR CAST(v.category AS String)" + LIKE.formatted(pattern)
                + " OR v.description" + LIKE.formatted(pattern);
    }

    private static String bestField(String pattern) {
        return "(CASE"
                + " WHEN v.title" + LIKE.formatted(pattern) + " THEN 0"
                + " WHEN " + inTags(pattern) + " THEN 1"
                + " WHEN v.author" + LIKE.formatted(pattern) + " THEN 2"
                + " WHEN CAST(v.category AS String)" + LIKE.formatted(pattern) + " THEN 3"
                + " ELSE 4 END)";
    }

    // A subquery instead of a join, so a video with several matching tags is listed once
    private static String inTags(String pattern) {
        return "EXISTS (SELECT 1 FROM Video tv JOIN tv.tags t WHERE tv = v AND t" + LIKE.formatted(pattern) + ")";
    }
}
