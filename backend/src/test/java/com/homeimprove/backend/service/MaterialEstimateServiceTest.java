package com.homeimprove.backend.service;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

@org.junit.jupiter.api.Tag("material-cost-entry")
class MaterialEstimateServiceTest {
    private MaterialEstimateRepository estimates;
    private UserRepository users;
    private ProjectRequestService projects;
    private MaterialEstimateService service;
    private User contractor;

    @BeforeEach
    void setup() {
        estimates = mock(MaterialEstimateRepository.class);
        users = mock(UserRepository.class);
        projects = mock(ProjectRequestService.class);
        service = new MaterialEstimateService(estimates, users, projects);
        contractor = new User();
        contractor.setId(7L); contractor.setRole("contractor"); contractor.setTrade("Plumbing");
        when(users.findById(7L)).thenReturn(Optional.of(contractor));
        ProjectRequest project = new ProjectRequest();
        project.setId(9L); project.setTrade("Plumbing"); project.setStatus("open");
        when(projects.requireOpenProject(9L)).thenReturn(project);
        when(estimates.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }
    private MaterialEstimateRequest.Material material(String name, String quantity, String cost) {
        return new MaterialEstimateRequest.Material(name, quantity == null ? null : new BigDecimal(quantity),
                cost == null ? null : new BigDecimal(cost), null);
    }
    private MaterialEstimateRequest request(MaterialEstimateRequest.Material... rows) {
        return new MaterialEstimateRequest(9L, Arrays.asList(rows));
    }
    @Test
    void savesAllRowsAndRoundsEachLineHalfUp() {
        var saved = service.submit(7L, request(material(" Pipe ", "1.5", "0.05"),
                material("Valve", "2", "4.25"), material("Included", "1", "0")));
        assertEquals(new BigDecimal("8.58"), saved.getTotalCost());
        assertEquals(7L, saved.getContractorId());
        assertEquals(9L, saved.getProjectRequestId());
        assertEquals(3, saved.getMaterials().size());
        assertEquals("Pipe", saved.getMaterials().getFirst().getName());
        assertNull(saved.getMaterials().getFirst().getDescription());
        verify(estimates).saveAndFlush(saved);
    }
    @Test
    void invalidRowsNeverSavePartialEstimate() {
        var invalid = List.of(material(" ", "1", "2"), material("Pipe", "0", "2"),
                material("Pipe", "-1", "2"), material("Pipe", null, "2"),
                material("Pipe", "1", null), material("Pipe", "1", "-1"),
                material("Pipe", "1", "0.001"), material("Pipe", "0.0001", "1"),
                material("Pipe", "1000001", "1"), material("Pipe", "1", "1000001"),
                material("x".repeat(101), "1", "2"),
                new MaterialEstimateRequest.Material("Pipe", BigDecimal.ONE, BigDecimal.ONE, "x".repeat(1001)));
        for (var row : invalid) {
            assertThrows(IllegalArgumentException.class, () -> service.submit(7L, request(material("Valid", "1", "1"), row)));
        }
        assertThrows(IllegalArgumentException.class, () -> service.submit(7L, request((MaterialEstimateRequest.Material) null)));
        verifyNoInteractions(estimates);
    }
    @Test
    void requiresMaterialsAndProjectAndBoundsTotal() {
        assertThrows(IllegalArgumentException.class, () -> service.submit(7L, request()));
        assertThrows(IllegalArgumentException.class, () -> service.submit(7L, new MaterialEstimateRequest(9L, null)));
        assertThrows(IllegalArgumentException.class, () -> service.submit(7L, new MaterialEstimateRequest(null, List.of())));
        assertThrows(IllegalArgumentException.class, () -> service.submit(7L,
                new MaterialEstimateRequest(9L, java.util.Collections.nCopies(101, material("Pipe", "1", "1")))));
        assertThrows(IllegalArgumentException.class, () -> service.submit(7L, request(material("Pipe", "1000000", "1000000"))));
        verifyNoInteractions(estimates);
    }
    @Test
    void rejectsMissingSessionCustomerAndOtherTrade() {
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> service.submit(null, request())).getStatusCode().value());
        contractor.setRole("customer");
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> service.submit(7L, request())).getStatusCode().value());
        contractor.setRole("contractor"); contractor.setTrade("Electrical");
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> service.submit(7L, request())).getStatusCode().value());
        verifyNoInteractions(estimates);
    }
    @Test
    void rejectsMissingOrAwardedProject() {
        when(projects.requireOpenProject(9L)).thenThrow(new IllegalArgumentException("Project is not available."));
        assertThrows(IllegalArgumentException.class, () -> service.submit(7L, request(material("Pipe", "1", "1"))));
        verifyNoInteractions(estimates);
    }
}
