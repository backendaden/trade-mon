package com.homeimprove.backend.service;

import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Input checks and answer clean-up; no call reaches the Claude API. */
class ProjectSuggestionServiceTest {

    private static final String JPEG = "data:image/jpeg;base64,/9j/4AAQSkZJRg==";

    @Test
    void acceptsDataUrlPhotos() {
        assertEquals(2, ProjectSuggestionService.toImageBlocks(List.of(JPEG, "data:image/png;base64,iVBORw0KGgo=")).size());
    }

    @Test
    void rejectsMissingTooManyOrForeignPhotos() {
        assertThrows(IllegalArgumentException.class, () -> ProjectSuggestionService.toImageBlocks(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> ProjectSuggestionService.toImageBlocks(List.of(JPEG, JPEG, JPEG, JPEG, JPEG)));
        assertThrows(IllegalArgumentException.class,
                () -> ProjectSuggestionService.toImageBlocks(List.of("data:image/gif;base64,R0lGOD==")));
        assertThrows(IllegalArgumentException.class,
                () -> ProjectSuggestionService.toImageBlocks(List.of("https://example.com/a.jpg")));
        assertThrows(IllegalArgumentException.class,
                () -> ProjectSuggestionService.toImageBlocks(List.of("data:image/jpeg;base64,not base64!")));
    }

    @Test
    void keepsOnlySupportedTrades() {
        var ok = ProjectSuggestionService.cleaned(new ProjectSuggestionService.Suggestion(
                " plumbing ", "Leaky sink", "Small", "Drip under the sink."));
        assertEquals("Plumbing", ok.trade());
        var none = ProjectSuggestionService.cleaned(new ProjectSuggestionService.Suggestion(
                "Painting", "Repaint bedroom", "Medium", "Walls need paint."));
        assertNull(none.trade());
    }

    @Test
    void onlyCustomersAndRulesWithoutAKey() {
        UserRepository users = mock(UserRepository.class);
        User contractor = new User();
        contractor.setRole("contractor");
        User customer = new User();
        customer.setRole("customer");
        when(users.findById(1L)).thenReturn(Optional.of(contractor));
        when(users.findById(2L)).thenReturn(Optional.of(customer));

        var service = new ProjectSuggestionService("", users, mock(com.homeimprove.backend.repository.ProjectRequestRepository.class));
        assertFalse(service.isConfigured());
        assertThrows(SecurityException.class, () -> service.suggest(1L, List.of(JPEG), null, ""));
        assertThrows(SecurityException.class, () -> service.suggest(null, List.of(JPEG), null, ""));
        // No key: the free rules read the description (photos alone are not enough).
        assertThrows(IllegalArgumentException.class, () -> service.suggest(2L, List.of(JPEG), null, ""));
        assertEquals("Plumbing", service.suggest(2L, List.of(), null, "Kitchen faucet is leaking").trade());
    }

    @Test
    void materialsEstimateIsCleanedAndTotalledByTheServer() {
        var draft = new ProjectSuggestionService.MaterialsDraft(java.util.Arrays.asList(
                new ProjectSuggestionService.MaterialItem("Tile", "60 sq ft", 180.004, 120),   // swapped range
                new ProjectSuggestionService.MaterialItem("Grout", "1 bag", -5, 25),           // negative low
                new ProjectSuggestionService.MaterialItem(" ", "x", 10, 10),                    // no name: dropped
                null), " Assumes a 6x10 floor. ");
        var estimate = ProjectSuggestionService.cleaned(draft, "now");
        assertEquals(2, estimate.items().size());
        assertEquals(120, estimate.items().get(0).lowCost(), 0.001);
        assertEquals(180, estimate.items().get(0).highCost(), 0.001);
        assertEquals(0, estimate.items().get(1).lowCost(), 0.001);
        assertEquals(120, estimate.lowTotal(), 0.001);
        assertEquals(205, estimate.highTotal(), 0.001);
        assertEquals("Assumes a 6x10 floor.", estimate.notes());
    }

    @Test
    void onlyTheOwnerCanAskForAMaterialsEstimate() {
        var projects = mock(com.homeimprove.backend.repository.ProjectRequestRepository.class);
        var project = new com.homeimprove.backend.model.ProjectRequest();
        project.setCustomerId(2L);
        when(projects.findById(5L)).thenReturn(Optional.of(project));
        var service = new ProjectSuggestionService("", mock(UserRepository.class), projects);
        assertThrows(SecurityException.class, () -> service.estimateMaterials(5L, 3L));
        assertThrows(SecurityException.class, () -> service.estimateMaterials(5L, null));
        assertThrows(IllegalArgumentException.class, () -> service.estimateMaterials(6L, 2L));
        project.setTrade("Plumbing");
        project.setDescription("Leaking faucet");
        var estimate = service.estimateMaterials(5L, 2L); // owner, no API key: rule-based list, saved
        assertFalse(estimate.items().isEmpty());
        assertTrue(estimate.lowTotal() > 0 && estimate.highTotal() >= estimate.lowTotal());
        org.mockito.Mockito.verify(projects).saveAiMaterials(org.mockito.ArgumentMatchers.eq(5L), org.mockito.ArgumentMatchers.anyString());
    }
}
