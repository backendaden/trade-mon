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
@org.junit.jupiter.api.Tag("customer-registration-profile")
@org.junit.jupiter.api.Tag("contractor-registration-profile")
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

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"Plumbing", "Electrical", "HVAC", "General Carpentry", "Tiling/Flooring"})
    void contractorRegistrationStoresEachSupportedTradeAndCredentials(String trade) {
        SignupRequest request = customer();
        request.setRole("contractor");
        request.setTrade(trade);
        request.setExperienceYears(12);
        request.setLicenseNumber(" LIC-123 ");
        request.setBusinessRegistration("REG-456");
        request.setInsuranceCompany("Example Insurance");
        request.setInsurancePolicy("POL-789");
        request.setSkills(List.of("repairs"));
        request.setBio("Experienced local contractor.");
        var result = service.signup(request, List.of(new MockMultipartFile("photos", "../work.jpg", "image/jpeg",
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0})));
        assertEquals("contractor", result.getRole());
        verify(users).saveAndFlush(argThat(u -> trade.equals(u.getTrade()) && u.getExperienceYears() == 12
                && "LIC-123".equals(u.getLicenseNumber()) && "REG-456".equals(u.getBusinessRegistration())
                && "POL-789".equals(u.getInsurancePolicy()) && "repairs".equals(u.getSkills())));
        verify(photos).save(argThat(photo -> photo.getContractorId().equals(42L)
                && !photo.getFileName().contains("..") && java.nio.file.Files.exists(uploads.resolve(photo.getFileName()))));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {-1, 61})
    void contractorRegistrationRejectsExperienceOutsideRange(int years) {
        SignupRequest request = customer();
        request.setRole("contractor");
        request.setTrade("Plumbing");
        request.setExperienceYears(years);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.signup(request, null))
                .getMessage().contains("between 0 and 60"));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void contractorRegistrationRejectsUnsupportedTrade() {
        SignupRequest request = customer();
        request.setRole("contractor");
        request.setTrade("Unsupported");
        assertThrows(IllegalArgumentException.class, () -> service.signup(request, null));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void failedPhotoPersistenceRemovesWrittenFiles() throws Exception {
        SignupRequest request = customer();
        request.setRole("contractor");
        request.setTrade("Plumbing");
        when(photos.save(any())).thenThrow(new IllegalStateException("storage unavailable"));
        var photo = new MockMultipartFile("photos", "work.jpg", "image/jpeg",
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0});
        assertThrows(IllegalStateException.class, () -> service.signup(request, List.of(photo)));
        try (var files = java.nio.file.Files.list(uploads)) {
            assertEquals(0, files.count());
        }
    }
}
