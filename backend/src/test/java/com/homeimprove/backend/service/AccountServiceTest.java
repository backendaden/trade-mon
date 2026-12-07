package com.homeimprove.backend.service;

import com.homeimprove.backend.model.LoginRequest;
import com.homeimprove.backend.model.SignupRequest;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.model.UserResponse;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.repository.WorkPhotoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Signup validation, BCrypt hashing and the plaintext-to-hash upgrade, without a database. */
class AccountServiceTest {

    @TempDir
    Path uploads;

    private UserRepository users;
    private WorkPhotoRepository photos;
    private AccountService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        photos = mock(WorkPhotoRepository.class);
        when(photos.findByContractorIdOrderByIdAsc(any())).thenReturn(List.of());
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> {
            User user = call.getArgument(0);
            user.setId(42L);
            return user;
        });
        service = new AccountService(users, new WorkPhotoService(photos, uploads.toString()));
    }

    private SignupRequest customer() {
        SignupRequest request = new SignupRequest();
        request.setRole("customer");
        request.setFirstName("Dana");
        request.setLastName("Reyes");
        request.setUsername("dana_r");
        request.setEmail("Dana@Example.com");
        request.setPhone("(412) 555 0134");
        request.setPassword("longenough");
        request.setServiceArea("15213");
        return request;
    }

    @Test
    void signupHashesPasswordAndNormalisesContactDetails() {
        UserResponse created = service.signup(customer(), null);

        assertEquals("dana@example.com", created.getEmail());
        assertEquals("412-555-0134", created.getPhone());
        verify(users).saveAndFlush(argThat(u -> u.getPassword().startsWith("$2") && !u.getPassword().equals("longenough")));
    }

    @Test
    void signupRejectsBadInputWithReadableMessages() {
        SignupRequest shortPassword = customer();
        shortPassword.setPassword("short");
        assertEquals("Passwords need at least 8 characters.",
                assertThrows(IllegalArgumentException.class, () -> service.signup(shortPassword, null)).getMessage());

        SignupRequest badPhone = customer();
        badPhone.setPhone("555-0134");
        assertThrows(IllegalArgumentException.class, () -> service.signup(badPhone, null));

        SignupRequest badRole = customer();
        badRole.setRole("admin");
        assertThrows(IllegalArgumentException.class, () -> service.signup(badRole, null));

        SignupRequest noLastName = customer();
        noLastName.setLastName("  ");
        assertEquals("Enter your last name.",
                assertThrows(IllegalArgumentException.class, () -> service.signup(noLastName, null)).getMessage());

        SignupRequest noFirstName = customer();
        noFirstName.setFirstName(null);
        assertEquals("Enter your first name.",
                assertThrows(IllegalArgumentException.class, () -> service.signup(noFirstName, null)).getMessage());
    }

    @Test
    void signupJoinsFirstAndLastIntoFullName() {
        SignupRequest spaced = customer();
        spaced.setFirstName("  Maria ");
        spaced.setLastName("De   La Cruz");
        service.signup(spaced, null);
        verify(users).saveAndFlush(argThat(u -> "Maria De La Cruz".equals(u.getFullName())));
    }

    @Test
    void signupRejectsTakenEmail() {
        when(users.existsByEmailIgnoreCase("dana@example.com")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.signup(customer(), null));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void contractorSignupStoresTradeAndExperienceAndHashesPassword() {
        SignupRequest contractor = customer();
        contractor.setRole("contractor");
        contractor.setTrade("Plumbing");
        contractor.setExperienceYears(8);
        contractor.setLicenseNumber("PA-12345");

        UserResponse created = service.signup(contractor, null);

        assertEquals("contractor", created.getRole());
        assertEquals("Plumbing", created.getTrade());
        assertEquals(Integer.valueOf(8), created.getExperienceYears());
        assertEquals("PA-12345", created.getLicenseNumber());
        verify(users).saveAndFlush(argThat(u ->
                "contractor".equals(u.getRole())
                        && "Plumbing".equals(u.getTrade())
                        && Integer.valueOf(8).equals(u.getExperienceYears())
                        && u.getPassword().startsWith("$2")
                        && !u.getPassword().equals("longenough")));
    }

    @Test
    void contractorNeedsBothInsuranceFieldsOrNeither() {
        SignupRequest contractor = customer();
        contractor.setRole("contractor");
        contractor.setTrade("Plumbing");
        contractor.setInsuranceCompany("Erie Insurance");
        assertThrows(IllegalArgumentException.class, () -> service.signup(contractor, null));
    }

    @Test
    void photosThatAreNotImagesAreRejectedEvenWithAnImageName() {
        SignupRequest contractor = customer();
        contractor.setRole("contractor");
        contractor.setTrade("Plumbing");
        MultipartFile fake = new MockMultipartFile("photos", "kitchen.jpg", "image/jpeg", "<script>".getBytes());

        assertThrows(IllegalArgumentException.class, () -> service.signup(contractor, List.of(fake)));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void customersCannotUploadPhotos() {
        MultipartFile jpeg = new MockMultipartFile("photos", "a.jpg", "image/jpeg",
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0});
        assertThrows(IllegalArgumentException.class, () -> service.signup(customer(), List.of(jpeg)));
    }

    @Test
    void loginByEmailUpgradesOldPlaintextPasswordToHash() {
        User old = new User();
        old.setId(7L);
        old.setUsername("testuser");
        old.setRole("customer");
        old.setPassword("testpass");
        when(users.findByEmailIgnoreCase("test@example.com")).thenReturn(Optional.of(old));

        LoginRequest request = new LoginRequest();
        request.setLogin("test@example.com");
        request.setPassword("testpass");

        assertTrue(service.login(request).isPresent());
        assertTrue(old.getPassword().startsWith("$2"));
        verify(users).save(old);

        // The hash now works, and the plaintext no longer matches as text.
        assertTrue(service.login(request).isPresent());
        request.setPassword("wrong");
        assertTrue(service.login(request).isEmpty());
    }

    @Test
    void loginWithUnknownUsernameFailsQuietly() {
        when(users.findByUsernameIgnoreCase(anyString())).thenReturn(Optional.empty());
        LoginRequest request = new LoginRequest();
        request.setLogin("nobody");
        request.setPassword("whatever1");
        assertTrue(service.login(request).isEmpty());
    }
}
