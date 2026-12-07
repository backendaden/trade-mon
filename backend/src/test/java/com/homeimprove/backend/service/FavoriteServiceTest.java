package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Favorite;
import com.homeimprove.backend.model.FavoriteContractor;
import com.homeimprove.backend.model.FavoriteRequest;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.FavoriteRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Saving, listing and removing a customer's favorite contractors, backed by an in-memory repository. */
class FavoriteServiceTest {

    private static final long CUSTOMER = 5L;
    private static final long CONTRACTOR = 2L;

    private final Map<Long, Favorite> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();
    private FavoriteRepository favorites;
    private FavoriteService service;

    @BeforeEach
    void setUp() {
        favorites = mock(FavoriteRepository.class);
        UserRepository users = mock(UserRepository.class);
        RatingService ratings = mock(RatingService.class);

        when(users.findById(CUSTOMER)).thenReturn(Optional.of(user(CUSTOMER, "customer")));
        when(users.findById(CONTRACTOR)).thenReturn(Optional.of(user(CONTRACTOR, "contractor")));
        when(ratings.averageStars(anyLong())).thenReturn(4.5);

        when(favorites.findByCustomerIdAndContractorId(anyLong(), anyLong())).thenAnswer(call ->
                store.values().stream()
                        .filter(f -> f.getCustomerId().equals(call.<Long>getArgument(0))
                                && f.getContractorId().equals(call.<Long>getArgument(1)))
                        .findFirst());
        when(favorites.save(any(Favorite.class))).thenAnswer(call -> {
            Favorite favorite = call.getArgument(0);
            if (favorite.getId() == null) favorite.setId(sequence.incrementAndGet());
            store.put(favorite.getId(), favorite);
            return favorite;
        });
        when(favorites.findByCustomerIdOrderByIdDesc(anyLong())).thenAnswer(call ->
                store.values().stream()
                        .filter(f -> f.getCustomerId().equals(call.<Long>getArgument(0)))
                        .sorted(Comparator.comparing(Favorite::getId).reversed())
                        .toList());
        doAnswer(call -> {
            store.remove(call.<Favorite>getArgument(0).getId());
            return null;
        }).when(favorites).delete(any(Favorite.class));

        service = new FavoriteService(favorites, users, ratings);
    }

    private static User user(long id, String role) {
        User user = new User();
        user.setId(id);
        user.setUsername(role + "-" + id);
        user.setRole(role);
        user.setTrade("contractor".equals(role) ? "Plumbing" : null);
        return user;
    }

    private static FavoriteRequest request(Long customerId, Long contractorId) {
        FavoriteRequest request = new FavoriteRequest();
        request.setCustomerId(customerId);
        request.setContractorId(contractorId);
        return request;
    }

    @Test
    void savesViewsAndRemovesAFavoriteWithoutDuplicating() {
        FavoriteContractor saved = service.save(request(CUSTOMER, CONTRACTOR));
        assertEquals(CONTRACTOR, saved.getContractorId());
        assertEquals("contractor-2", saved.getUsername());
        assertEquals("Plumbing", saved.getTrade());

        // Saving the same pair again returns the existing favorite, not a second row.
        service.save(request(CUSTOMER, CONTRACTOR));
        verify(favorites, times(1)).save(any(Favorite.class));

        List<FavoriteContractor> listed = service.findForCustomer(CUSTOMER);
        assertEquals(1, listed.size());
        assertEquals(CONTRACTOR, listed.get(0).getContractorId());

        service.remove(request(CUSTOMER, CONTRACTOR));
        verify(favorites).delete(any(Favorite.class));
        assertTrue(service.findForCustomer(CUSTOMER).isEmpty());
    }

    @Test
    void rejectsSavingAsANonCustomerAndRemovingWithoutBothIds() {
        // A contractor id in the customer slot is refused.
        assertThrows(IllegalArgumentException.class, () -> service.save(request(CONTRACTOR, CONTRACTOR)));
        assertThrows(IllegalArgumentException.class, () -> service.findForCustomer(null));
        assertThrows(IllegalArgumentException.class, () -> service.remove(request(CUSTOMER, null)));
    }
}
