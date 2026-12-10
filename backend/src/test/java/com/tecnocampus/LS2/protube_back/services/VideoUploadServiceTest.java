package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.storage.LocalMediaStorage;
import com.tecnocampus.LS2.protube_back.storage.MediaCleanupEvent;
import com.tecnocampus.LS2.protube_back.storage.MediaCleanupListener;
import com.tecnocampus.LS2.protube_back.controller.dto.UploadVideoRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.VideoDetailResponse;
import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.domain.VideoCategory;
import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoUploadServiceTest {

    // Smallest valid headers: an MP4 starts with the size of its "ftyp" box and the box type, a WebM with the EBML id
    private static final byte[] VIDEO_BYTES = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 1, 2};
    private static final byte[] WEBM_BYTES = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 1, 2, 3};
    // Smallest valid image headers: JPEG, PNG and WebP (a RIFF container with "WEBP" at bytes 8-12)
    private static final byte[] IMAGE_BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 9, 8, 7};
    private static final byte[] PNG_BYTES = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] WEBP_BYTES = {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P'};

    @Mock
    VideoRepository videoRepository;

    @Mock
    UserRepository userRepository;

    @TempDir
    Path storeDir;

    VideoUploadService service;
    MediaCleanupListener listener;
    // Events published by the service; the tests end the "transaction" by handing them to the listener
    List<MediaCleanupEvent> events;

    @BeforeEach
    void setUp() {
        LocalMediaStorage storage = new LocalMediaStorage(storeDir);
        listener = new MediaCleanupListener(storage);
        events = new ArrayList<>();
        service = new VideoUploadService(videoRepository, userRepository, storage,
                event -> events.add((MediaCleanupEvent) event));
    }

    /** What Spring does after a rollback: MediaCleanupListener.onRollback for each published event. */
    private void rollBack() {
        events.forEach(listener::onRollback);
    }

    /** What Spring does after a commit: MediaCleanupListener.onCommit for each published event. */
    private void commit() {
        events.forEach(listener::onCommit);
    }

    private static UploadVideoRequest request(List<String> tags) {
        return new UploadVideoRequest("  My trip  ", "Day one\n#travel", tags, VideoCategory.TRAVEL_AND_EVENTS, true,
                95, 1920, 1080);
    }

    private static MockMultipartFile video() {
        return new MockMultipartFile("video", "trip.mp4", "video/mp4", VIDEO_BYTES);
    }

    private static MockMultipartFile thumbnail() {
        return new MockMultipartFile("thumbnail", "frame.jpg", "image/jpeg", IMAGE_BYTES);
    }

    private void givenUser() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(new User("alice", "a@a.com", "hash")));
    }

    private List<Path> storedFiles() throws IOException {
        try (Stream<Path> files = Files.list(storeDir)) {
            return files.toList();
        }
    }

    @Test
    void storesTheFilesAndSavesTheVideoOwnedByTheUser() throws IOException {
        givenUser();
        when(videoRepository.saveAndFlush(any(Video.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VideoDetailResponse response = service.upload("alice", request(List.of("Beach")), video(), thumbnail());

        ArgumentCaptor<Video> saved = ArgumentCaptor.forClass(Video.class);
        verify(videoRepository).saveAndFlush(saved.capture());
        Video video = saved.getValue();
        assertEquals("My trip", video.getTitle());
        assertEquals("Day one\n#travel", video.getDescription());
        assertEquals("alice", video.getAuthor());
        assertEquals("alice", video.getUploader().getUsername());
        assertEquals(95, video.getDurationSeconds());
        assertEquals(1920, video.getWidth());
        assertEquals(1080, video.getHeight());
        assertEquals(List.of("Beach"), video.getTags());
        assertEquals(VideoCategory.TRAVEL_AND_EVENTS, video.getCategory());
        assertTrue(video.isAgeRestricted());
        assertTrue(Duration.between(video.getPublishedAt(), Instant.now()).abs().getSeconds() < 5);
        assertTrue(video.getStoreId().startsWith("upload-"));

        assertEquals(video.getStoreId() + ".mp4", video.getVideoFile());
        assertEquals(video.getStoreId() + "-thumbnail.jpg", video.getThumbnailFile());
        assertArrayEquals(VIDEO_BYTES, Files.readAllBytes(storeDir.resolve(video.getVideoFile())));
        assertArrayEquals(IMAGE_BYTES, Files.readAllBytes(storeDir.resolve(video.getThumbnailFile())));

        assertEquals("/media/" + video.getVideoFile(), response.videoUrl());
        assertEquals(List.of("Beach"), response.tags());
        assertTrue(response.ageRestricted());
    }

    @Test
    void keepsWebmVideosAndPngThumbnailsWithTheirExtension() {
        givenUser();
        when(videoRepository.saveAndFlush(any(Video.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VideoDetailResponse response = service.upload("alice", request(null),
                new MockMultipartFile("video", "clip.webm", "video/webm", WEBM_BYTES),
                new MockMultipartFile("thumbnail", "frame.png", "image/png", PNG_BYTES));

        assertTrue(response.videoUrl().endsWith(".webm"));
        assertTrue(response.thumbnailUrl().endsWith("-thumbnail.png"));
        assertEquals(List.of(), response.tags());
    }

    @Test
    void savesABlankDescriptionAsNull() {
        givenUser();
        when(videoRepository.saveAndFlush(any(Video.class))).thenAnswer(invocation -> invocation.getArgument(0));
        UploadVideoRequest request = new UploadVideoRequest("Title", "   ", List.of(), null, false, 0, null, null);

        VideoDetailResponse response = service.upload("alice", request, video(), thumbnail());

        assertEquals(null, response.description());
    }

    @Test
    void rejectsAMissingVideo() throws IOException {
        InvalidUploadException e = assertThrows(InvalidUploadException.class, () -> service.upload("alice",
                request(List.of()), new MockMultipartFile("video", new byte[0]), thumbnail()));

        assertEquals("video", e.getField());
        assertEquals("The video file is required", e.getMessage());
        verify(videoRepository, never()).saveAndFlush(any());
        assertTrue(storedFiles().isEmpty());
    }

    @Test
    void rejectsAnUnsupportedVideoFormat() {
        MockMultipartFile avi = new MockMultipartFile("video", "clip.avi", "video/x-msvideo", VIDEO_BYTES);

        InvalidUploadException e = assertThrows(InvalidUploadException.class,
                () -> service.upload("alice", request(List.of()), avi, thumbnail()));

        assertEquals("video", e.getField());
        assertEquals("The video must be an MP4 or WebM file", e.getMessage());
    }

    private void assertRejectedContent(MockMultipartFile video) throws IOException {
        InvalidUploadException e = assertThrows(InvalidUploadException.class,
                () -> service.upload("alice", request(List.of()), video, thumbnail()));

        assertEquals("video", e.getField());
        assertEquals("error.upload.video.content", e.getMessageKey());
        assertEquals("The content of the video does not match its format (MP4 or WebM)", e.getMessage());
        verify(videoRepository, never()).saveAndFlush(any());
        assertTrue(storedFiles().isEmpty());
    }

    @Test
    void rejectsATextFileRenamedToMp4() throws IOException {
        byte[] text = "This is not a video, only some text.".getBytes(StandardCharsets.UTF_8);

        assertRejectedContent(new MockMultipartFile("video", "notes.mp4", "video/mp4", text));
    }

    @Test
    void rejectsAVideoShorterThanTheHeader() throws IOException {
        byte[] truncated = {0, 0, 0, 0x18, 'f', 't'};

        assertRejectedContent(new MockMultipartFile("video", "cut.mp4", "video/mp4", truncated));
    }

    @Test
    void rejectsAWebmDeclaredAsMp4() throws IOException {
        assertRejectedContent(new MockMultipartFile("video", "clip.mp4", "video/mp4", WEBM_BYTES));
    }

    @Test
    void rejectsAnMp4DeclaredAsWebm() throws IOException {
        assertRejectedContent(new MockMultipartFile("video", "clip.webm", "video/webm", VIDEO_BYTES));
    }

    @Test
    void acceptsTheSmallestHeaderOfEachFormat() {
        assertTrue(VideoUploadService.hasSignature(new byte[]{0, 0, 0, 0x20, 'f', 't', 'y', 'p'}, "mp4"));
        assertTrue(VideoUploadService.hasSignature(new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3}, "webm"));
        assertTrue(VideoUploadService.hasSignature(new byte[]{(byte) 0x89, 'P', 'N', 'G'}, "png"));
        assertTrue(VideoUploadService.hasSignature(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "jpg"));
        assertTrue(VideoUploadService.hasSignature(WEBP_BYTES, "webp"));
    }

    @Test
    void rejectsHeadersThatAreTooShortOrDifferent() {
        assertFalse(VideoUploadService.hasSignature(new byte[]{0x1A, 0x45, (byte) 0xDF}, "webm"));
        assertFalse(VideoUploadService.hasSignature(new byte[0], "mp4"));
        // A RIFF file that is not a WebP, e.g. a WAV sound
        assertFalse(VideoUploadService.hasSignature(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'A', 'V', 'E'},
                "webp"));
        assertFalse(VideoUploadService.hasSignature(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E'}, "webp"));
    }

    private void assertRejectedThumbnail(MockMultipartFile thumbnail) throws IOException {
        InvalidUploadException e = assertThrows(InvalidUploadException.class,
                () -> service.upload("alice", request(List.of()), video(), thumbnail));

        assertEquals("thumbnail", e.getField());
        assertEquals("error.upload.thumbnail.content", e.getMessageKey());
        assertEquals("The content of the thumbnail does not match its format (JPG, PNG or WebP)", e.getMessage());
        verify(videoRepository, never()).saveAndFlush(any());
        assertTrue(storedFiles().isEmpty());
    }

    @Test
    void rejectsATextFileRenamedToPng() throws IOException {
        byte[] text = "not an image".getBytes(StandardCharsets.UTF_8);

        assertRejectedThumbnail(new MockMultipartFile("thumbnail", "frame.png", "image/png", text));
    }

    @Test
    void rejectsAPngDeclaredAsJpeg() throws IOException {
        assertRejectedThumbnail(new MockMultipartFile("thumbnail", "frame.jpg", "image/jpeg", PNG_BYTES));
    }

    @Test
    void rejectsAJpegDeclaredAsWebp() throws IOException {
        assertRejectedThumbnail(new MockMultipartFile("thumbnail", "frame.webp", "image/webp", IMAGE_BYTES));
    }

    @Test
    void acceptsAWebpThumbnail() {
        givenUser();
        when(videoRepository.saveAndFlush(any(Video.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VideoDetailResponse response = service.upload("alice", request(List.of()), video(),
                new MockMultipartFile("thumbnail", "frame.webp", "image/webp", WEBP_BYTES));

        assertTrue(response.thumbnailUrl().endsWith("-thumbnail.webp"));
    }

    @Test
    void failsWithAStorageErrorWhenTheVideoCannotBeRead() throws IOException {
        MultipartFile video = mock(MultipartFile.class);
        when(video.isEmpty()).thenReturn(false);
        when(video.getContentType()).thenReturn("video/mp4");
        when(video.getInputStream()).thenThrow(new IOException("broken upload"));

        assertThrows(VideoStorageException.class,
                () -> service.upload("alice", request(List.of()), video, thumbnail()));

        verify(videoRepository, never()).saveAndFlush(any());
        assertTrue(storedFiles().isEmpty());
    }

    @Test
    void rejectsAThumbnailThatIsNotAnImage() {
        MockMultipartFile pdf = new MockMultipartFile("thumbnail", "a.pdf", "application/pdf", IMAGE_BYTES);

        InvalidUploadException e = assertThrows(InvalidUploadException.class,
                () -> service.upload("alice", request(List.of()), video(), pdf));

        assertEquals("thumbnail", e.getField());
    }

    @Test
    void rejectsAThumbnailWithoutContentType() {
        MockMultipartFile unknown = new MockMultipartFile("thumbnail", "a", null, IMAGE_BYTES);

        assertThrows(InvalidUploadException.class, () -> service.upload("alice", request(List.of()), video(), unknown));
    }

    @Test
    void rejectsAThumbnailBiggerThanTwoMegabytes() {
        byte[] big = new byte[(int) VideoUploadService.MAX_THUMBNAIL_BYTES + 1];
        MockMultipartFile thumbnail = new MockMultipartFile("thumbnail", "big.jpg", "image/jpeg", big);

        InvalidUploadException e = assertThrows(InvalidUploadException.class,
                () -> service.upload("alice", request(List.of()), video(), thumbnail));

        assertEquals("The thumbnail must be at most 2 MB", e.getMessage());
    }

    @Test
    void rejectsAUserThatNoLongerExists() throws IOException {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class,
                () -> service.upload("ghost", request(List.of()), video(), thumbnail()));
        assertTrue(storedFiles().isEmpty());
    }

    @Test
    void asksToDeleteBothNewFilesIfTheTransactionRollsBack() {
        givenUser();
        when(videoRepository.saveAndFlush(any(Video.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.upload("alice", request(List.of()), video(), thumbnail());

        ArgumentCaptor<Video> saved = ArgumentCaptor.forClass(Video.class);
        verify(videoRepository).saveAndFlush(saved.capture());
        assertEquals(List.of(new MediaCleanupEvent(List.of(),
                List.of(saved.getValue().getVideoFile(), saved.getValue().getThumbnailFile()))), events);
    }

    @Test
    void keepsTheFilesWhenTheTransactionCommits() throws IOException {
        givenUser();
        when(videoRepository.saveAndFlush(any(Video.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.upload("alice", request(List.of()), video(), thumbnail());
        commit();

        assertEquals(2, storedFiles().size());
    }

    @Test
    void deletesTheFilesWhenTheVideoCannotBeSaved() throws IOException {
        givenUser();
        DataIntegrityViolationException failure = new DataIntegrityViolationException("boom");
        when(videoRepository.saveAndFlush(any(Video.class))).thenThrow(failure);

        DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class,
                () -> service.upload("alice", request(List.of()), video(), thumbnail()));
        // Not deleted directly: the files wait for the end of the transaction
        assertEquals(2, storedFiles().size());
        rollBack();

        assertSame(failure, thrown);
        assertTrue(storedFiles().isEmpty());
    }

    @Test
    void publishesNothingWhenTheUploadIsRejectedBeforeWritingFiles() {
        assertThrows(InvalidUploadException.class, () -> service.upload("alice", request(List.of()),
                new MockMultipartFile("video", "clip.avi", "video/x-msvideo", VIDEO_BYTES), thumbnail()));

        assertTrue(events.isEmpty());
    }

    @Test
    void deletesTheVideoWhenTheThumbnailCannotBeWritten() throws IOException {
        givenUser();
        MultipartFile thumbnail = mock(MultipartFile.class);
        when(thumbnail.isEmpty()).thenReturn(false);
        when(thumbnail.getContentType()).thenReturn("image/jpeg");
        when(thumbnail.getSize()).thenReturn(10L);
        when(thumbnail.getInputStream()).thenReturn(new ByteArrayInputStream(IMAGE_BYTES));
        doThrow(new IOException("disk full")).when(thumbnail).transferTo(any(Path.class));

        assertThrows(VideoStorageException.class,
                () -> service.upload("alice", request(List.of()), video(), thumbnail));
        // The video was written before the thumbnail failed
        assertEquals(1, storedFiles().size());
        rollBack();

        assertTrue(storedFiles().isEmpty());
        verify(videoRepository, never()).saveAndFlush(any());
    }
}
