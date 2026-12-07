package com.homeimprove.backend;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.ProjectRequestRepository;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.MaterialEstimateService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@org.junit.jupiter.api.Tag("customer-cost-view")
class MaterialEstimateViewTest {
    @Autowired MaterialEstimateService service;
    @Autowired ProjectRequestRepository projects;
    @Autowired UserRepository users;
    @Autowired EntityManager entityManager;

    private Long account(String role) {
        User user = new User();
        user.setUsername(UUID.randomUUID().toString());
        user.setRole(role);
        user.setPassword("test-only");
        user.setTrade("Plumbing");
        return users.save(user).getId();
    }

    private Long project(Long owner) {
        ProjectRequest project = new ProjectRequest();
        project.setCustomerId(owner);
        project.setTrade("Plumbing");
        project.setLocation("16057");
        project.setDescription("Test project");
        return projects.save(project).getId();
    }

    private Long submit(Long contractor, Long project) {
        var quantity = new BigDecimal("0.125");
        var cost = new BigDecimal("0.04");
        return service.submit(contractor, new MaterialEstimateRequest(project, List.of(
                new MaterialEstimateRequest.Material("Pipe", quantity, cost, "Copper"),
                new MaterialEstimateRequest.Material("Tube", quantity, cost, null)
        ))).getId();
    }

    @Test
    void reloadsSubmittedRowsAndScopesEachListToTheSignedInAccount() {
        Long owner = account("customer");
        Long otherOwner = account("customer");
        Long contractor = account("contractor");
        Long competitor = account("contractor");
        Long project = project(owner);
        Long first = submit(contractor, project);
        Long second = submit(competitor, project);
        Long unrelated = submit(competitor, project(otherOwner));
        entityManager.flush();
        entityManager.clear();

        var owned = service.visibleEstimates(owner);
        assertEquals(List.of(second, first), owned.stream().map(MaterialEstimateViewResponse::id).toList());
        var authored = service.visibleEstimates(contractor);
        assertEquals(List.of(first), authored.stream().map(MaterialEstimateViewResponse::id).toList());
        assertEquals(List.of(unrelated), service.visibleEstimates(otherOwner).stream()
                .map(MaterialEstimateViewResponse::id).toList());
        assertTrue(service.visibleEstimates(account("customer")).isEmpty());

        var estimate = authored.getFirst();
        assertEquals(project, estimate.projectRequestId());
        var rows = estimate.materials();
        assertEquals(List.of("Pipe", "Tube"), rows.stream().map(MaterialEstimateViewResponse.Material::name).toList());
        assertEquals(new BigDecimal("0.125"), rows.getFirst().quantity());
        assertEquals(new BigDecimal("0.04"), rows.getFirst().unitCost());
        assertEquals("Copper", rows.getFirst().description());
        assertNull(rows.getLast().description());
        assertEquals(new BigDecimal("0.01"), rows.getFirst().lineTotal());
        assertEquals(new BigDecimal("0.01"), rows.getLast().lineTotal());
        assertEquals(new BigDecimal("0.02"), estimate.totalCost());
    }

    @Test
    void requiresAnAuthenticatedAccount() {
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> service.visibleEstimates(null))
                .getStatusCode().value());
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> service.visibleEstimates(-1L))
                .getStatusCode().value());
    }
}
