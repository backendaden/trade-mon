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
    void onlyCustomersAndOnlyWhenConfigured() {
        UserRepository users = mock(UserRepository.class);
        User contractor = new User();
        contractor.setRole("contractor");
        User customer = new User();
        customer.setRole("customer");
        when(users.findById(1L)).thenReturn(Optional.of(contractor));
        when(users.findById(2L)).thenReturn(Optional.of(customer));

        var service = new ProjectSuggestionService("", users);
        assertFalse(service.isConfigured());
        assertThrows(SecurityException.class, () -> service.suggest(1L, List.of(JPEG), null, ""));
        assertThrows(SecurityException.class, () -> service.suggest(null, List.of(JPEG), null, ""));
        assertThrows(IllegalStateException.class, () -> service.suggest(2L, List.of(JPEG), null, ""));
    }
}
