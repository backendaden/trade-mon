package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.RatingRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@org.junit.jupiter.api.Tag("ratings-reviews")
class RatingServiceTest {

    private final RatingRepository ratings = mock(RatingRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final RatingService service = new RatingService(ratings, users);

    private static User user(long id, String role) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        return u;
    }

    @BeforeEach
    void people() {
        when(users.findById(5L)).thenReturn(Optional.of(user(5, "customer")));
        when(users.findById(9L)).thenReturn(Optional.of(user(9, "contractor")));
        when(users.findById(6L)).thenReturn(Optional.of(user(6, "customer")));
        when(ratings.findFirstByContractorIdAndCustomerIdOrderByIdDesc(9L, 5L)).thenReturn(Optional.empty());
        when(ratings.save(any(Rating.class))).thenAnswer(call -> call.getArgument(0));
        // Customer 5 has a finished job with contractor 9.
        when(ratings.countCompletedJobs(5L, 9L)).thenReturn(1L);
    }

    @Test
    void aCustomerWithNoCompletedJobCannotRate() {
        when(ratings.countCompletedJobs(6L, 9L)).thenReturn(0L);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.submit(6L, 9L, 5, null));
        assertTrue(e.getMessage().contains("completed a job"));
        verify(ratings, never()).save(any(Rating.class));
    }

    @Test
    void aCustomerCanOnlyDeleteTheirOwnRating() {
        Rating theirs = new Rating();
        theirs.setId(40L);
        theirs.setCustomerId(6L);
        theirs.setContractorId(9L);
        when(ratings.findById(40L)).thenReturn(Optional.of(theirs));
        assertThrows(SecurityException.class, () -> service.delete(5L, 40L));
        service.delete(6L, 40L);
        verify(ratings).delete(theirs);
    }

    @Test
    void savesAValidRatingForTheLoggedInCustomer() {
        Rating saved = service.submit(5L, 9L, 4, "  Great work  ");
        assertEquals(5L, saved.getCustomerId());
        assertEquals(9L, saved.getContractorId());
        assertEquals(4, saved.getStars());
        assertEquals("Great work", saved.getComment());
    }

    @Test
    void aRatingWithNoLoginIsRefused() {
        assertThrows(SecurityException.class, () -> service.submit(null, 9L, 5, null));
        verify(ratings, never()).save(any(Rating.class));
    }

    @Test
    void aContractorCannotLeaveRatings() {
        assertThrows(SecurityException.class, () -> service.submit(9L, 9L, 5, null));
    }

    @Test
    void onlyContractorsCanBeRated() {
        assertThrows(IllegalArgumentException.class, () -> service.submit(5L, 6L, 5, null));
        assertThrows(IllegalArgumentException.class, () -> service.submit(5L, 12345L, 5, null));
        assertThrows(IllegalArgumentException.class, () -> service.submit(5L, null, 5, null));
    }

    @Test
    void starsMustBeOneToFive() {
        assertThrows(IllegalArgumentException.class, () -> service.submit(5L, 9L, 0, null));
        assertThrows(IllegalArgumentException.class, () -> service.submit(5L, 9L, 6, null));
        assertThrows(IllegalArgumentException.class, () -> service.submit(5L, 9L, null, null));
    }

    @Test
    void aSecondRatingReplacesTheFirstInsteadOfAddingAnother() {
        Rating earlier = new Rating();
        earlier.setId(77L);
        earlier.setStars(2);
        when(ratings.findFirstByContractorIdAndCustomerIdOrderByIdDesc(9L, 5L)).thenReturn(Optional.of(earlier));

        Rating saved = service.submit(5L, 9L, 5, null);

        assertEquals(77L, saved.getId());
        assertEquals(5, saved.getStars());
    }

    @Test
    void commentsAreCleanedAndLimited() {
        assertNull(RatingService.cleanComment("   "));
        assertNull(RatingService.cleanComment(null));
        assertEquals("Nice", RatingService.cleanComment("Ni\u0000ce"));
        assertThrows(IllegalArgumentException.class, () -> RatingService.cleanComment("x".repeat(1001)));
    }
}
