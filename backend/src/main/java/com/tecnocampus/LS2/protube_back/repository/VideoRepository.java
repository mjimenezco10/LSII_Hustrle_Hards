package com.tecnocampus.LS2.protube_back.repository;

import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VideoRepository extends JpaRepository<Video, Long>, VideoSearchRepository {

    /**
     * Uploaded videos keep the username of the uploader as author: renames it when the user changes the username.
     */
    @Modifying
    @Query("UPDATE Video v SET v.author = :author WHERE v.uploader = :uploader")
    int renameAuthorOfUploads(@Param("uploader") User uploader, @Param("author") String author);

    /**
     * Deleting a video: reads it and locks its row until the transaction ends. Comments, ratings, favourites and views
     * added meanwhile wait for the lock, so none can appear between deleting them and deleting the video. Native
     * because the PESSIMISTIC_WRITE of Hibernate is FOR NO KEY UPDATE, which does not stop rows that point to this one.
     */
    @Query(value = "SELECT * FROM videos WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Video> findByIdForDeletion(@Param("id") Long id);

    boolean existsByStoreId(String storeId);

    // US-13: a channel exists when at least one video has it as author
    boolean existsByAuthor(String author);

    /**
     * US-11: counters of every video uploaded by {@code username}, newest first, in a single query (the correlated
     * subqueries avoid loading the comments, views, ratings and favourites of each video one by one).
     */
    @Query("""
            SELECT new com.tecnocampus.LS2.protube_back.repository.VideoStatistics(
                v.id, v.title, v.thumbnailFile, v.publishedAt,
                (SELECT count(vw) FROM VideoView vw WHERE vw.video = v),
                (SELECT count(vw) FROM VideoView vw WHERE vw.video = v AND vw.viewer IS NOT NULL),
                (SELECT count(c) FROM Comment c WHERE c.video = v AND c.deletedAt IS NULL),
                (SELECT coalesce(sum(c.likeCount), 0L) FROM Comment c WHERE c.video = v),
                (SELECT avg(r.score) FROM Rating r WHERE r.video = v),
                (SELECT count(r) FROM Rating r WHERE r.video = v),
                (SELECT count(f) FROM Favourite f WHERE f.video = v))
            FROM Video v
            WHERE v.uploader.username = :username
            ORDER BY v.publishedAt DESC, v.id DESC
            """)
    List<VideoStatistics> findStatisticsByUploader(@Param("username") String username);

    // US-03: videos shown on a profile (the author of an upload is the username of its uploader)
    long countByAuthor(String author);

    Page<Video> findByAuthor(String author, Pageable pageable);

    // Deleting an account: the videos it uploaded
    List<Video> findByUploader(User uploader);
}
