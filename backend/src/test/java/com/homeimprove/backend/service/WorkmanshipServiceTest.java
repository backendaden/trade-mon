package com.homeimprove.backend.service;

import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.repository.WorkPhotoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Image preparation, score clean-up and the "no key" path; no call reaches the Claude API. */
class WorkmanshipServiceTest {

    @Test
    void largePhotosAreScaledDownForClaude(@TempDir Path dir) throws Exception {
        Path big = dir.resolve("big.png");
        ImageIO.write(new BufferedImage(4000, 3000, BufferedImage.TYPE_INT_ARGB), "png", big.toFile());
        assertTrue(WorkmanshipService.imageBlock(big).isPresent());
        BufferedImage scaled = ImageIO.read(new java.io.ByteArrayInputStream(
                WorkmanshipService.asJpeg(ImageIO.read(big.toFile()))));
        assertEquals(1568, scaled.getWidth());
        assertEquals(1176, scaled.getHeight());
    }

    @Test
    void unreadableFilesAreSkipped(@TempDir Path dir) throws Exception {
        Path junk = dir.resolve("junk.jpg");
        Files.writeString(junk, "not an image");
        assertTrue(WorkmanshipService.imageBlock(junk).isEmpty());
        assertTrue(WorkmanshipService.imageBlock(dir.resolve("missing.jpg")).isEmpty());
    }

    @Test
    void scoresAreClampedAndNonWorkPhotosAreLeftUnrated() {
        UserRepository users = mock(UserRepository.class);
        var service = new WorkmanshipService("", mock(WorkPhotoRepository.class), mock(WorkPhotoService.class), users);

        service.save(7L, new WorkmanshipService.Review(true, 140, " Clean tile lines. "));
        verify(users).saveWorkmanship(7L, 100, "Clean tile lines.");

        service.save(8L, new WorkmanshipService.Review(false, 70, "These are logos, not finished work."));
        verify(users).saveWorkmanship(8L, null, "These are logos, not finished work.");
    }

    @Test
    void withoutAKeyNothingIsScored() {
        WorkPhotoRepository photos = mock(WorkPhotoRepository.class);
        UserRepository users = mock(UserRepository.class);
        var service = new WorkmanshipService("", photos, mock(WorkPhotoService.class), users);
        service.onPhotosChanged(new WorkPhotoService.PhotosChanged(7L));
        verifyNoInteractions(photos, users);
    }
}
