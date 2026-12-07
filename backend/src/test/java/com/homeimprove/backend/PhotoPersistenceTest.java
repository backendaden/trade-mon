package com.homeimprove.backend;

import com.homeimprove.backend.controller.WorkPhotoController;
import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.*;
import com.homeimprove.backend.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Committed fixtures live only in the explicitly configured disposable test database. */
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "TRADEMON_DISPOSABLE_DB", matches = "true")
@org.junit.jupiter.api.Tag("contractor-registration-profile")
@org.junit.jupiter.api.Tag("project-requests")
class PhotoPersistenceTest {
    @TempDir Path uploads;
    private ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(BackendApplication.class).run(
            "--server.port=0", "--app.uploads.dir=" + uploads.toAbsolutePath());
    }
    private long user(ConfigurableApplicationContext app, String role) {
        User u = new User(); u.setUsername(UUID.randomUUID().toString());
        u.setPassword("test-only"); u.setRole(role); u.setTrade("Plumbing");
        return app.getBean(UserRepository.class).saveAndFlush(u).getId();
    }
    private MockHttpSession session(long id) {
        var session = new MockHttpSession(); session.setAttribute("userId",id); return session;
    }
    private MockMultipartFile photo() {
        try {
            var bytes=new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB),"jpg",bytes);
            return new MockMultipartFile("photos", "../../photo.jpg", "text/plain",bytes.toByteArray());
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    @Test void uploadsSurviveApplicationRestartAndOwnershipAndRollbackProtectFiles() throws Exception {
        long contractor, stranger, project, photoId;
        String image = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(photo().getBytes());
        Path file;
        try (var app = start()) {
            contractor=user(app,"contractor"); stranger=user(app,"contractor");
            long customer=user(app,"customer");
            var service=app.getBean(WorkPhotoService.class);
            var mvc=MockMvcBuilders.standaloneSetup(app.getBean(WorkPhotoController.class)).build();
            mvc.perform(multipart("/api/work-photos").file(photo()).session(session(contractor))
                .header("X-Requested-With","TradeMon")).andExpect(status().isOk());
            photoId=service.idsFor(contractor).getFirst();
            file=service.fileFor(service.find(photoId).orElseThrow()).orElseThrow();
            assertTrue(file.startsWith(uploads));
            var request=new ProjectRequestRequest(); request.setCustomerId(customer); request.setTrade("Plumbing");
            request.setDescription("Photo persistence"); request.setLocation("16057"); request.setPhotos(List.of(image));
            project=app.getBean(ProjectRequestService.class).open(request).getId();
            var tx=new TransactionTemplate(app.getBean(PlatformTransactionManager.class));
            tx.executeWithoutResult(status -> { service.add(contractor,List.of(photo())); status.setRollbackOnly(); });
            assertEquals(1,service.idsFor(contractor).size());
            try (var files=Files.list(uploads)) { assertEquals(1,files.count()); }
            tx.executeWithoutResult(status -> { service.delete(contractor,photoId); status.setRollbackOnly(); });
            assertTrue(Files.exists(file)); assertTrue(service.find(photoId).isPresent());
            var failing=new MockMultipartFile("photos","broken.jpg","image/jpeg",photo().getBytes()) {
                private int reads;
                @Override public java.io.InputStream getInputStream() throws java.io.IOException {
                    if (++reads == 1) return super.getInputStream(); // Header validation succeeds.
                    return new java.io.InputStream() {
                        @Override public int read() throws java.io.IOException { throw new java.io.IOException("Simulated disk/stream failure"); }
                    };
                }
            };
            assertThrows(IllegalStateException.class,()->service.add(contractor,List.of(photo(),failing)));
            assertEquals(1,service.idsFor(contractor).size());
            try (var files=Files.list(uploads)) { assertEquals(1,files.count()); }
        }
        try (var app = start()) {
            var service=app.getBean(WorkPhotoService.class);
            var mvc=MockMvcBuilders.standaloneSetup(app.getBean(WorkPhotoController.class)).build();
            mvc.perform(get("/api/work-photos/"+photoId)).andExpect(status().isOk())
                .andExpect(content().bytes(photo().getBytes())).andExpect(header().string("X-Content-Type-Options","nosniff"));
            assertEquals(List.of(image),app.getBean(ProjectRequestService.class).findById(project).orElseThrow().getPhotos());
            mvc.perform(delete("/api/work-photos/"+photoId).session(session(stranger)).header("X-Requested-With","TradeMon"))
                .andExpect(status().isForbidden());
            mvc.perform(delete("/api/work-photos/"+photoId).header("X-Requested-With","TradeMon"))
                .andExpect(status().isUnauthorized());
            mvc.perform(multipart("/api/work-photos").file(photo()).session(session(contractor)))
                .andExpect(status().isNotFound());
            assertTrue(Files.exists(file)); assertTrue(service.find(photoId).isPresent());
            try (var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
                var attempts=new ArrayList<java.util.concurrent.Callable<Boolean>>();
                for (int i=0;i<5;i++) attempts.add(() -> {
                    try { service.add(contractor,List.of(photo())); return true; }
                    catch (IllegalArgumentException limit) { return false; }
                });
                int successes=0;
                for (var result:pool.invokeAll(attempts)) if (result.get()) successes++;
                assertEquals(4,successes); assertEquals(5,service.idsFor(contractor).size());
                try (var files=Files.list(uploads)) { assertEquals(5,files.count()); }
            }
            mvc.perform(delete("/api/work-photos/"+photoId).session(session(contractor)).header("X-Requested-With","TradeMon"))
                .andExpect(status().isOk());
            assertFalse(Files.exists(file)); assertTrue(service.find(photoId).isEmpty());
        }
    }
}
