package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.controller.dto.UploadVideoRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.VideoDetailResponse;
import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import com.tecnocampus.LS2.protube_back.storage.MediaCleanupEvent;
import com.tecnocampus.LS2.protube_back.storage.MediaStorage;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * US-06: stores an uploaded video and its thumbnail in the media storage and adds the video to the catalog.
 * Either everything is saved or nothing is: the upload publishes a {@link MediaCleanupEvent} with the keys of the new
 * files, and {@code MediaCleanupListener} deletes them if the transaction rolls back (Observer pattern, see
 * docs/adr/0003-observer-media-cleanup.md). Files are never deleted directly here.
 */
@Service
public class VideoUploadService {

    // Formats every browser can play with the <video> tag, by content type -> file extension
    static final Map<String, String> VIDEO_TYPES = Map.of("video/mp4", "mp4", "video/webm", "webm");
    static final Map<String, String> IMAGE_TYPES = Map.of("image/jpeg", "jpg", "image/png", "png", "image/webp", "webp");
    // Magic bytes of each format, by file extension: every part must be found at its offset. An MP4 has the box type
    // "ftyp" at bytes 4-8, a WebM starts with the EBML id, a WebP is a RIFF container with "WEBP" at bytes 8-12
    static final Map<String, List<Signature>> SIGNATURES = Map.of(
            "mp4", List.of(new Signature(4, ascii("ftyp"))),
            "webm", List.of(new Signature(0, new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3})),
            "png", List.of(new Signature(0, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47})),
            "jpg", List.of(new Signature(0, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})),
            "webp", List.of(new Signature(0, ascii("RIFF")), new Signature(8, ascii("WEBP"))));
    // Bytes of the header read to check the format; the rest of the file is never read here
    static final int HEADER_BYTES = 12;
    // Same limit as YouTube's custom thumbnails
    static final long MAX_THUMBNAIL_BYTES = 2L * 1024 * 1024;

    private final VideoRepository videoRepository;
    private final UserRepository userRepository;
    private final MediaStorage mediaStorage;
    private final ApplicationEventPublisher events;

    public VideoUploadService(VideoRepository videoRepository, UserRepository userRepository,
                              MediaStorage mediaStorage, ApplicationEventPublisher events) {
        this.videoRepository = videoRepository;
        this.userRepository = userRepository;
        this.mediaStorage = mediaStorage;
        this.events = events;
    }

    /**
     * Publishes the video as {@code username}, dated now. The new files are deleted if the transaction rolls back
     * ({@link MediaCleanupEvent}); every exception below is unchecked, so all of them roll it back.
     *
     * @throws InvalidUploadException     if a file is missing, empty, too big or of an unsupported format, or if the
     *                                    content of a file does not match its declared format
     * @throws InvalidCredentialsException if the user of the token no longer exists
     * @throws VideoStorageException      if the files cannot be written to the store
     */
    @Transactional
    @CacheEvict(cacheNames = VideoService.VIDEO_PAGES_CACHE, allEntries = true)
    public VideoDetailResponse upload(String username, UploadVideoRequest request, MultipartFile videoFile,
                                      MultipartFile thumbnailFile) {
        String videoExtension = extensionOf(videoFile, VIDEO_TYPES, "video",
                "error.upload.video.type", "The video must be an MP4 or WebM file");
        checkContent(videoFile, videoExtension, "video",
                "The content of the video does not match its format (MP4 or WebM)");
        String thumbnailExtension = extensionOf(thumbnailFile, IMAGE_TYPES, "thumbnail",
                "error.upload.thumbnail.type", "The thumbnail must be a JPG, PNG or WebP image");
        if (thumbnailFile.getSize() > MAX_THUMBNAIL_BYTES) {
            throw new InvalidUploadException("thumbnail", "error.upload.thumbnail.size",
                    "The thumbnail must be at most 2 MB");
        }
        checkContent(thumbnailFile, thumbnailExtension, "thumbnail",
                "The content of the thumbnail does not match its format (JPG, PNG or WebP)");
        User uploader = userRepository.findByUsername(username).orElseThrow(InvalidCredentialsException::new);

        String storeId = "upload-" + UUID.randomUUID();
        String videoKey = storeId + "." + videoExtension;
        String thumbnailKey = storeId + "-thumbnail." + thumbnailExtension;
        // Published before writing anything: if the transaction rolls back for any reason (a file that cannot be
        // written, a database error, a failed commit), MediaCleanupListener deletes both files (ADR-0003)
        events.publishEvent(new MediaCleanupEvent(List.of(), List.of(videoKey, thumbnailKey)));
        try {
            mediaStorage.save(videoKey, videoFile);
            mediaStorage.save(thumbnailKey, thumbnailFile);
        } catch (IOException e) {
            throw new VideoStorageException(e);
        }

        Video video = new Video(storeId, request.title().trim(), blankToNull(request.description()),
                uploader.getUsername(), request.durationSeconds(), request.width(), request.height(),
                Instant.now(), videoKey, thumbnailKey);
        video.setTags(VideoTags.normalize(request.tags()));
        video.setCategory(request.category());
        video.setAgeRestricted(request.ageRestricted());
        video.setUploader(uploader);
        // saveAndFlush so a database error is thrown here, inside the method, and not only when committing
        return VideoDetailResponse.from(videoRepository.saveAndFlush(video));
    }

    private static String extensionOf(MultipartFile file, Map<String, String> allowedTypes, String field,
                                      String messageKey, String message) {
        if (file == null || file.isEmpty()) {
            throw new InvalidUploadException(field, "error.upload." + field + ".required",
                    "The " + field + " file is required");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        String extension = allowedTypes.get(contentType);
        if (extension == null) {
            throw new InvalidUploadException(field, messageKey, message);
        }
        return extension;
    }

    /**
     * Checks that the content of an uploaded file really is of its declared format, reading only its first bytes, so a
     * file of any kind sent as {@code video/mp4} or {@code image/png} is not published. Runs before anything is
     * written to the storage.
     *
     * @throws InvalidUploadException if the header does not have the magic bytes of {@code extension}; the error is
     *                                on {@code field}, with the key {@code error.upload.<field>.content}
     * @throws VideoStorageException  if the uploaded file cannot be read
     */
    private static void checkContent(MultipartFile file, String extension, String field, String message) {
        byte[] header;
        try (InputStream in = file.getInputStream()) {
            header = in.readNBytes(HEADER_BYTES);
        } catch (IOException e) {
            throw new VideoStorageException(e);
        }
        if (!hasSignature(header, extension)) {
            throw new InvalidUploadException(field, "error.upload." + field + ".content", message);
        }
    }

    /** Whether {@code header} has every part of the magic bytes of the format of {@code extension}. */
    static boolean hasSignature(byte[] header, String extension) {
        return SIGNATURES.get(extension).stream().allMatch(signature -> signature.isIn(header));
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    /** Bytes that a format has at a fixed position of the file. A class, not a record, because it holds an array. */
    static final class Signature {

        private final int offset;
        private final byte[] bytes;

        Signature(int offset, byte[] bytes) {
            this.offset = offset;
            this.bytes = bytes.clone();
        }

        boolean isIn(byte[] header) {
            int end = offset + bytes.length;
            return header.length >= end && Arrays.equals(header, offset, end, bytes, 0, bytes.length);
        }
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
