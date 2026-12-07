package com.homeimprove.backend;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.*;
import com.homeimprove.backend.service.*;
import com.homeimprove.backend.controller.UserController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@org.junit.jupiter.api.Tag("project-requests")
@org.junit.jupiter.api.Tag("contractor-bids")
class V4PersistenceTest {
    @Autowired UserRepository users;
    @Autowired ProjectRequestService projects;
    @Autowired QuoteService quotes;
    @Autowired MaterialEstimateService estimates;
    @Autowired UserController profiles;
    @Autowired ContractService contracts;
    @Autowired ContractRepository contractRows;
    @Autowired EntityManager em;
    User user(String role) {
        User u = new User(); u.setUsername(UUID.randomUUID().toString()); u.setPassword("test");
        u.setRole(role); u.setTrade("Plumbing"); return users.saveAndFlush(u);
    }
    ProjectRequestRequest request(User owner) {
        var r = new ProjectRequestRequest(); r.setCustomerId(owner.getId());r.setTrade("Plumbing");
        r.setDescription("Repair sink");r.setLocation("16057");return r;
    }
    QuoteResponse quote(User contractor, Long project) {
        var r = new QuoteRequest();r.setContractorId(contractor.getId());r.setProjectRequestId(project);
        r.setJobTitle("Repair");r.setDescription("Repair sink");r.setPrice(new BigDecimal("100.00"));
        r.setEstimatedDays(1);r.setStartDate(LocalDate.now().plusDays(10));return quotes.submit(r);
    }
    MaterialEstimate estimate(User contractor, Long project, String cost) {
        return estimates.submit(contractor.getId(), new MaterialEstimateRequest(project, List.of(
            new MaterialEstimateRequest.Material("Pipe", new BigDecimal("0.125"), new BigDecimal(cost), null))));
    }
    // A request from a signed-in owner: the X-Requested-With header plus a session carrying their id.
    jakarta.servlet.http.HttpServletRequest asUser(Long id) {
        var req = new org.springframework.mock.web.MockHttpServletRequest();
        req.addHeader("X-Requested-With", "TradeMon");
        req.getSession(true).setAttribute("userId", id);
        return req;
    }
    @Test void editsOwnEstimateInPlaceAndRecalculatesRoundedLines() {
        var owner=user("customer"); var contractor=user("contractor");
        var project=projects.open(request(owner)); var original=estimate(contractor,project.getId(),"8.00");
        em.refresh(original); // Compare the database's timestamp precision, not JVM nanoseconds.
        var created=original.getCreatedAt();
        var change=new MaterialEstimateRequest(project.getId(), List.of(
            new MaterialEstimateRequest.Material("Pipe", new BigDecimal("0.125"), new BigDecimal("0.12"), "Updated"),
            new MaterialEstimateRequest.Material("Valve", new BigDecimal("2"), new BigDecimal("3.25"), null)));
        var saved=estimates.update(contractor.getId(),original.getId(),change);
        em.flush(); em.clear();
        var read=estimates.visibleEstimates(owner.getId()).getFirst();
        assertEquals(original.getId(),saved.getId()); assertEquals(new BigDecimal("6.52"),read.totalCost());
        assertEquals(2,read.materials().size());
        assertEquals(created,em.find(MaterialEstimate.class,original.getId()).getCreatedAt());
    }
    @Test void estimateEditsRejectOtherUsersAndProjectReassignment() {
        var owner=user("customer"); var contractor=user("contractor"); var other=user("contractor");
        var project=projects.open(request(owner)); var original=estimate(contractor,project.getId(),"8.00");
        var change=new MaterialEstimateRequest(project.getId(), List.of(
            new MaterialEstimateRequest.Material("Pipe", BigDecimal.ONE, BigDecimal.TEN, null)));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->estimates.update(other.getId(),original.getId(),change));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->estimates.update(owner.getId(),original.getId(),change));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->estimates.update(null,original.getId(),change));
        assertThrows(IllegalArgumentException.class,()->estimates.update(contractor.getId(),original.getId(),new MaterialEstimateRequest(-1L,change.materials())));
        assertThrows(IllegalArgumentException.class,()->estimates.update(contractor.getId(),original.getId(),new MaterialEstimateRequest(project.getId(),List.of())));
        assertEquals(new BigDecimal("1.00"),original.getTotalCost());
        projects.markAwarded(project.getId());
        assertThrows(IllegalArgumentException.class,()->estimates.update(contractor.getId(),original.getId(),change));
    }
    @Test void linksOnlyLatestEstimateForSameProjectAndContractorAndRoundsEachLine() {
        var owner=user("customer");var contractor=user("contractor");var competitor=user("contractor");
        var project=projects.open(request(owner));var other=projects.open(request(owner));
        var q=quote(contractor,project.getId());
        assertNull(q.getMaterialEstimate());assertEquals(new BigDecimal("100.00"), q.getPrice());
        estimate(contractor,project.getId(),"0.04");
        var latest=estimate(contractor,project.getId(),"0.12");
        estimate(competitor,project.getId(),"999.00");estimate(contractor,other.getId(),"888.00");
        em.flush();em.clear();
        var read=quotes.findById(q.getId()).orElseThrow();
        assertEquals(latest.getId(),read.getMaterialEstimate().id());
        assertEquals(new BigDecimal("0.02"),read.getMaterialEstimate().totalCost());
        assertEquals(new BigDecimal("100.00"),read.getPrice());
        quotes.accept(q.getId(),owner.getId());
        assertThrows(IllegalArgumentException.class,()->estimate(contractor,project.getId(),"50.00"));
    }
    @Test void contractUsesInclusiveQuoteTotalAndRejectsDoubleCountedMaterials() {
        var owner=user("customer"); owner.setFullName("Test Customer"); users.saveAndFlush(owner);
        var contractor=user("contractor"); contractor.setFullName("Test Contractor"); users.saveAndFlush(contractor);
        var project=projects.open(request(owner)); var q=quote(contractor,project.getId());
        estimate(contractor,project.getId(),"80.00"); // $10 materials already included in the $100 quote.
        var request=new ContractRequest(); request.setQuoteId(q.getId());
        request.setCustomerUsername(owner.getUsername());request.setCustomerName("Test Customer");
        request.setContractorName("Test Contractor");request.setProjectName("Repair");request.setDescription("Repair sink");
        request.setStartDate(LocalDate.now().plusDays(10).toString());request.setEndDate(LocalDate.now().plusDays(11).toString());
        request.setTerms("Payment on completion");request.setCost("110.00");
        assertThrows(IllegalArgumentException.class,()->contracts.create(contractor.getId(),request));
        request.setCost("100.00");var contract=contracts.create(contractor.getId(),request);
        em.flush();em.clear();
        assertEquals(new BigDecimal("100.00"),contractRows.findById(contract.getId()).orElseThrow().getCost());
        assertEquals(new BigDecimal("100.00"),quotes.findById(q.getId()).orElseThrow().getPrice());
    }
    @Test void projectPhotosPersistAndInvalidPhotosAreRejected() {
        var owner=user("customer");var r=request(owner);
        r.setPhotos(List.of("data:image/jpeg;base64,/9j/"));
        var saved=projects.open(r);em.flush();em.clear();
        assertEquals(r.getPhotos(),projects.findById(saved.getId()).orElseThrow().getPhotos());
        r.setPhotos(List.of("data:image/jpeg;base64,not base64"));
        assertThrows(IllegalArgumentException.class,()->projects.open(r));
        r.setPhotos(Collections.nCopies(5,"data:image/jpeg;base64,/9j/"));
        assertThrows(IllegalArgumentException.class,()->projects.open(r));
    }
    @Test void legacyPhotoImportPreservesExistingPhotosAndRejectsOtherOwners() {
        var owner=user("customer");var other=user("customer");var project=projects.open(request(owner));
        var photos=List.of("data:image/jpeg;base64,/9j/");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->projects.importPhotos(project.getId(),other.getId(),photos));
        projects.importPhotos(project.getId(),owner.getId(),photos);em.flush();em.clear();
        assertEquals(photos,projects.findById(project.getId()).orElseThrow().getPhotos());
        assertThrows(IllegalArgumentException.class,()->projects.importPhotos(project.getId(),owner.getId(),List.of()));
    }
    @Test void customerProfileUsesExistingDatabaseFieldsAndPreservesContact() {
        var owner=user("customer");var r=new ProfileUpdateRequest();r.setServiceArea("16057");
        r.setBio("Customer notes");r.setEmail("first@example.com");r.setPhone("412-555-0134");
        assertEquals(200,profiles.updateProfile(owner.getId(),r,asUser(owner.getId())).getStatusCode().value());
        em.flush();em.clear();
        var saved=users.findById(owner.getId()).orElseThrow();
        assertEquals("Customer notes",saved.getBio());assertEquals("first@example.com",saved.getEmail());
        assertEquals("4125550134",saved.getPhone());
        r.setEmail("replacement@example.com");r.setPhone("9999999999");
        profiles.updateProfile(owner.getId(),r,asUser(owner.getId()));em.flush();em.clear();
        assertEquals("first@example.com",users.findById(owner.getId()).orElseThrow().getEmail());
    }
    @Test void profileEditRejectsOtherOwnersMissingSessionAndMissingHeader() {
        var owner=user("customer");var other=user("customer");
        var r=new ProfileUpdateRequest();r.setServiceArea("16057");
        // Someone else's session -> 403 (no IDOR by changing the id in the URL).
        assertEquals(403,profiles.updateProfile(owner.getId(),r,asUser(other.getId())).getStatusCode().value());
        // Signed out -> 401.
        var noSession=new org.springframework.mock.web.MockHttpServletRequest();
        noSession.addHeader("X-Requested-With","TradeMon");
        assertEquals(401,profiles.updateProfile(owner.getId(),r,noSession).getStatusCode().value());
        // Missing the client header -> 403.
        var noHeader=new org.springframework.mock.web.MockHttpServletRequest();
        noHeader.getSession(true).setAttribute("userId",owner.getId());
        assertEquals(403,profiles.updateProfile(owner.getId(),r,noHeader).getStatusCode().value());
        // None of the rejected calls wrote anything.
        em.flush();em.clear();
        assertNull(users.findById(owner.getId()).orElseThrow().getServiceArea());
    }
}
