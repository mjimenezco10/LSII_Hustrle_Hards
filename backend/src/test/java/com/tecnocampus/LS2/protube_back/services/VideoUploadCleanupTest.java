package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.controller.dto.UploadVideoRequest;
import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * US-06 with real Spring transactions (ADR-0003): the files of an upload are deleted by MediaCleanupListener only
 * when the transaction rolls back, whatever makes it roll back, and are kept when it commits. The repositories are
 * mocks, so these tests never write to the database; the transactions and the listener are the real ones.
 */
@SpringBootTest(properties = "pro_tube.load_initial_data=false")
class VideoUploadCleanupTest {

    private static final Path STORE = createStore();
    private static final byte[] MP4 = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2};

    @DynamicPropertySource
    static void store(DynamicPropertyRegistry registry) {
        registry.add("pro_tube.store.dir", () -> STORE + "/");
    }

    @Autowired
    VideoUploadService service;

    @Autowired
    TransactionTemplate transaction;

    @MockBean
    VideoRepository videoRepository;

    @MockBean
    UserRepository userRepository;

    private static Path createStore() {
        try {
            return Files.createTempDirectory("upload-cleanup");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @AfterAll
    static void deleteStore() throws IOException {
        FileSystemUtils.deleteRecursively(STORE);
    }

    @BeforeEach
    void setUp() throws IOException {
        FileSystemUtils.deleteRecursively(STORE);
        Files.createDirectories(STORE);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(new User("alice", "a@a.com", "hash")));
        when(videoRepository.saveAndFlush(any(Video.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static UploadVideoRequest request() {
        return new UploadVideoRequest("My trip", null, List.of(), null, false, 10, null, null);
    }

    private static MockMultipartFile video() {
        return new MockMultipartFile("video", "trip.mp4", "video/mp4", MP4);
    }

    private static MockMultipartFile thumbnail() {
        return new MockMultipartFile("thumbnail", "frame.jpg", "image/jpeg", JPEG);
    }

    private static List<Path> storedFiles() throws IOException {
        try (Stream<Path> files = Files.list(STORE)) {
            return files.toList();
        }
    }

    @Test
    void keepsTheFilesWhenTheTransactionCommits() throws IOException {
        service.upload("alice", request(), video(), thumbnail());

        assertEquals(2, storedFiles().size());
    }

    @Test
    void deletesTheFilesWhenTheDatabaseRejectsTheVideo() throws IOException {
        when(videoRepository.saveAndFlush(any(Video.class))).thenThrow(new DataIntegrityViolationException("boom"));

        assertThrows(DataIntegrityViolationException.class,
                () -> service.upload("alice", request(), video(), thumbnail()));

        assertEquals(List.of(), storedFiles());
    }

    @Test
    void deletesTheVideoWhenTheThumbnailCannotBeWritten() throws IOException {
        MultipartFile thumbnail = mock(MultipartFile.class);
        when(thumbnail.isEmpty()).thenReturn(false);
        when(thumbnail.getContentType()).thenReturn("image/jpeg");
        when(thumbnail.getSize()).thenReturn((long) JPEG.length);
        when(thumbnail.getInputStream()).thenReturn(new ByteArrayInputStream(JPEG));
        doThrow(new IOException("disk full")).when(thumbnail).transferTo(any(Path.class));

        assertThrows(VideoStorageException.class, () -> service.upload("alice", request(), video(), thumbnail));

        assertEquals(List.of(), storedFiles());
    }

    // The case the old try/catch could not handle: the upload method ends fine, but the commit does not happen
    @Test
    void deletesTheFilesWhenTheCommitFailsAfterTheVideoWasSaved() throws IOException {
        transaction.executeWithoutResult(status -> {
            service.upload("alice", request(), video(), thumbnail());
            assertEquals(2, filesIn(STORE));
            status.setRollbackOnly();
        });

        assertEquals(List.of(), storedFiles());
    }

    private static long filesIn(Path dir) {
        try (Stream<Path> files = Files.list(dir)) {
            return files.count();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
