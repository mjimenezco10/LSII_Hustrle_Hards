package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.controller.dto.UploadVideoRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.VideoDetailResponse;
import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import com.tecnocampus.LS2.protube_back.storage.MediaStorage;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * US-06: stores an uploaded video and its thumbnail in the media storage and adds the video to the catalog.
 * Either everything is saved or nothing is: if any step fails, the files already written are deleted.
 */
@Service
public class VideoUploadService {

    // Formats every browser can play with the <video> tag, by content type -> file extension
    static final Map<String, String> VIDEO_TYPES = Map.of("video/mp4", "mp4", "video/webm", "webm");
    static final Map<String, String> IMAGE_TYPES = Map.of("image/jpeg", "jpg", "image/png", "png", "image/webp", "webp");
    // Magic bytes of each video format: an MP4 has the box type "ftyp" at bytes 4-8, a WebM starts with the EBML id
    static final byte[] MP4_SIGNATURE = "ftyp".getBytes(StandardCharsets.US_ASCII);
    static final byte[] WEBM_SIGNATURE = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3};
    // Bytes of the header read to check the format; the rest of the file is never read here
    static final int VIDEO_HEADER_BYTES = 8;
    // Same limit as YouTube's custom thumbnails
    static final long MAX_THUMBNAIL_BYTES = 2L * 1024 * 1024;

    private final VideoRepository videoRepository;
    private final UserRepository userRepository;
    private final MediaStorage mediaStorage;

    public VideoUploadService(VideoRepository videoRepository, UserRepository userRepository,
                              MediaStorage mediaStorage) {
        this.videoRepository = videoRepository;
        this.userRepository = userRepository;
        this.mediaStorage = mediaStorage;
    }

    /**
     * Publishes the video as {@code username}, dated now.
     *
     * @throws InvalidUploadException     if a file is missing, empty, too big or of an unsupported format, or if the
     *                                    content of the video does not match its declared format
     * @throws InvalidCredentialsException if the user of the token no longer exists
     * @throws VideoStorageException      if the files cannot be written to the store
     */
    @Transactional
    @CacheEvict(cacheNames = VideoService.VIDEO_PAGES_CACHE, allEntries = true)
    public VideoDetailResponse upload(String username, UploadVideoRequest request, MultipartFile videoFile,
                                      MultipartFile thumbnailFile) {
        String videoExtension = extensionOf(videoFile, VIDEO_TYPES, "video",
                "error.upload.video.type", "The video must be an MP4 or WebM file");
        checkVideoContent(videoFile, videoExtension);
        String thumbnailExtension = extensionOf(thumbnailFile, IMAGE_TYPES, "thumbnail",
                "error.upload.thumbnail.type", "The thumbnail must be a JPG, PNG or WebP image");
        if (thumbnailFile.getSize() > MAX_THUMBNAIL_BYTES) {
            throw new InvalidUploadException("thumbnail", "error.upload.thumbnail.size",
                    "The thumbnail must be at most 2 MB");
        }
        User uploader = userRepository.findByUsername(username).orElseThrow(InvalidCredentialsException::new);

        String storeId = "upload-" + UUID.randomUUID();
        String videoKey = storeId + "." + videoExtension;
        String thumbnailKey = storeId + "-thumbnail." + thumbnailExtension;
        try {
            mediaStorage.save(videoKey, videoFile);
            mediaStorage.save(thumbnailKey, thumbnailFile);

            Video video = new Video(storeId, request.title().trim(), blankToNull(request.description()),
                    uploader.getUsername(), request.durationSeconds(), request.width(), request.height(),
                    Instant.now(), videoKey, thumbnailKey);
            video.setTags(VideoTags.normalize(request.tags()));
            video.setCategory(request.category());
            video.setAgeRestricted(request.ageRestricted());
            video.setUploader(uploader);
            // saveAndFlush so a database error happens here, while the files can still be deleted
            return VideoDetailResponse.from(videoRepository.saveAndFlush(video));
        } catch (IOException e) {
            deleteQuietly(videoKey, thumbnailKey);
            throw new VideoStorageException(e);
        } catch (RuntimeException e) {
            deleteQuietly(videoKey, thumbnailKey);
            throw e;
        }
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
     * Checks that the content of the video really is of its declared format, reading only the first bytes, so a file
     * of any kind sent as {@code video/mp4} is not published. Runs before anything is written to the storage.
     *
     * @throws InvalidUploadException if the header does not have the magic bytes of {@code extension}
     * @throws VideoStorageException  if the uploaded file cannot be read
     */
    private static void checkVideoContent(MultipartFile file, String extension) {
        byte[] header;
        try (InputStream in = file.getInputStream()) {
            header = in.readNBytes(VIDEO_HEADER_BYTES);
        } catch (IOException e) {
            throw new VideoStorageException(e);
        }
        if (!hasVideoSignature(header, extension)) {
            throw new InvalidUploadException("video", "error.upload.video.content",
                    "The content of the video does not match its format (MP4 or WebM)");
        }
    }

    /**
     * Whether {@code header} has the magic bytes of the video format of {@code extension} ({@code mp4} or
     * {@code webm}).
     */
    static boolean hasVideoSignature(byte[] header, String extension) {
        boolean webm = "webm".equals(extension);
        byte[] signature = webm ? WEBM_SIGNATURE : MP4_SIGNATURE;
        int offset = webm ? 0 : 4;
        int end = offset + signature.length;
        return header.length >= end && Arrays.equals(header, offset, end, signature, 0, signature.length);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private void deleteQuietly(String... keys) {
        for (String key : keys) {
            mediaStorage.deleteQuietly(key);
        }
    }
}
