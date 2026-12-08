package com.homeimprove.backend.service;

import com.homeimprove.backend.model.ProjectRequest;
import com.homeimprove.backend.model.ProjectRequestRequest;
import com.homeimprove.backend.model.ProjectRequestResponse;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.ProjectRequestRepository;
import com.homeimprove.backend.repository.QuoteRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Project requests: what a customer wants done, where, and in which trade.
 *
 * This is what matching runs against. The five supported trades live here as
 * the server-side list, so a request for a trade nobody offers is refused
 * rather than quietly returning no contractors.
 */
@Service
@org.springframework.transaction.annotation.Transactional
public class ProjectRequestService {

    /** The five supported trades. Must match the TRADES list in the React pages. */
    public static final List<String> TRADES = List.of(
            "General Carpentry", "Electrical", "Plumbing", "HVAC", "Tiling/Flooring");

    private static final int MAX_DESCRIPTION = 1000;

    private final ProjectRequestRepository projectRequestRepository;
    private final QuoteRepository quoteRepository;
    private final UserRepository userRepository;

    /** Used only to remove a deleted project's material estimates (that table has no cascade). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.jdbc.core.simple.JdbcClient jdbc;

    public ProjectRequestService(ProjectRequestRepository projectRequestRepository,
                                 QuoteRepository quoteRepository,
                                 UserRepository userRepository) {
        this.projectRequestRepository = projectRequestRepository;
        this.quoteRepository = quoteRepository;
        this.userRepository = userRepository;
    }

    public ProjectRequestResponse open(ProjectRequestRequest request) {
        User customer = requireCustomer(request.getCustomerId());

        ProjectRequest project = new ProjectRequest();
        project.setCustomerId(customer.getId());
        project.setTrade(requireTrade(request.getTrade()));
        project.setDescription(requireDescription(request.getDescription()));
        project.setLocation(requireLocation(request.getLocation()));
        project.setStatus(ProjectRequest.OPEN);
        project.setPhotos(validatePhotos(request.getPhotos()));
        project.setInspirationPhotos(validatePhotos(request.getInspirationPhotos()));

        return toResponse(projectRequestRepository.save(project), customer);
    }

    public List<ProjectRequestResponse> findForCustomer(Long customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("A customer id is required to list project requests.");
        }
        List<ProjectRequestResponse> responses = new ArrayList<>();
        for (ProjectRequest project : projectRequestRepository.findByCustomerIdOrderByIdDesc(customerId)) {
            responses.add(toResponse(project));
        }
        return responses;
    }

    /**
     * Open requests a contractor can quote on: their trade only, still open.
     * A contractor with no trade set sees nothing rather than everything.
     */
    public List<ProjectRequestResponse> findOpenForContractor(Long contractorId) {
        if (contractorId == null) {
            throw new IllegalArgumentException("A contractor id is required to list open projects.");
        }
        User contractor = userRepository.findById(contractorId)
                .orElseThrow(() -> new IllegalArgumentException("That contractor account no longer exists. Log in again."));
        if (!"contractor".equalsIgnoreCase(contractor.getRole())) {
            throw new IllegalArgumentException("Only contractor accounts can browse open projects.");
        }
        if (contractor.getTrade() == null || contractor.getTrade().isBlank()) {
            throw new IllegalArgumentException("Set your trade on your profile before browsing open projects.");
        }

        List<ProjectRequestResponse> responses = new ArrayList<>();
        for (ProjectRequest project
                : projectRequestRepository.findByTradeAndStatusOrderByIdDesc(contractor.getTrade(), ProjectRequest.OPEN)) {
            responses.add(toResponse(project));
        }
        return responses;
    }

    public Optional<ProjectRequestResponse> findById(Long id) {
        return projectRequestRepository.findById(id).map(this::toResponse);
    }

    public ProjectRequest requireOpenProject(Long id) {
        ProjectRequest project = projectRequestRepository.findForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("That project request no longer exists."));
        if (!ProjectRequest.OPEN.equals(project.getStatus())) {
            throw new IllegalArgumentException("That project has already been awarded, so it is not taking quotes.");
        }
        return project;
    }

    public ProjectRequestResponse importPhotos(Long id, Long customerId, List<String> photos) {
        if (customerId == null) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Log in to import project photos.");
        var project = projectRequestRepository.findForUpdate(id).orElseThrow(() -> new IllegalArgumentException("That project no longer exists."));
        if (!project.getCustomerId().equals(customerId)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "Only the project owner can import its photos.");
        if (!project.getPhotos().isEmpty()) throw new IllegalArgumentException("This project already has saved photos. Existing photos were preserved.");
        project.setPhotos(validatePhotos(photos));
        return toResponse(projectRequestRepository.save(project));
    }

    /**
     * The owner edits an open project. The trade can only change while no
     * contractor has quoted yet, because those quotes were written for it.
     */
    public ProjectRequestResponse update(Long id, Long customerId, ProjectRequestRequest request) {
        ProjectRequest project = requireOwnOpenProject(id, customerId, "edit");
        String trade = requireTrade(request.getTrade());
        if (!trade.equals(project.getTrade())
                && !quoteRepository.findByProjectRequestIdOrderByIdDesc(id).isEmpty()) {
            throw new IllegalArgumentException("Contractors have already quoted this project, so its trade cannot change.");
        }
        project.setTrade(trade);
        project.setDescription(requireDescription(request.getDescription()));
        project.setLocation(requireLocation(request.getLocation()));
        return toResponse(projectRequestRepository.save(project));
    }

    /**
     * The owner deletes an open project. Its unanswered quotes, material
     * estimates and photos go with it. An awarded project is kept, because a
     * job, schedule and contract hang off it.
     */
    public void delete(Long id, Long customerId) {
        ProjectRequest project = requireOwnOpenProject(id, customerId, "delete");
        if (jdbc != null) {
            jdbc.sql("DELETE FROM material_estimates WHERE project_request_id = ?").param(project.getId()).update();
        }
        projectRequestRepository.delete(project);
    }

    private ProjectRequest requireOwnOpenProject(Long id, Long customerId, String action) {
        if (customerId == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED, "Log in to " + action + " your project.");
        }
        ProjectRequest project = projectRequestRepository.findForUpdate(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "That project request no longer exists."));
        if (!project.getCustomerId().equals(customerId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "Only the customer who posted this project can " + action + " it.");
        }
        if (!ProjectRequest.OPEN.equals(project.getStatus())) {
            throw new IllegalArgumentException("This project has been awarded, so it can no longer be changed or deleted.");
        }
        return project;
    }

    /** Only the project's owner sees all of its quotes; contractors would otherwise see each other's prices. */
    public boolean canSeeQuotes(Long projectId, Long userId) {
        if (userId == null) {
            return false;
        }
        return projectRequestRepository.findById(projectId)
                .map(project -> project.getCustomerId().equals(userId))
                .orElse(false);
    }

    public void markAwarded(Long projectRequestId) {
        projectRequestRepository.findById(projectRequestId).ifPresent(project -> {
            project.setStatus(ProjectRequest.AWARDED);
            projectRequestRepository.save(project);
        });
    }

    private ProjectRequestResponse toResponse(ProjectRequest project) {
        return toResponse(project, userRepository.findById(project.getCustomerId()).orElse(null));
    }

    private ProjectRequestResponse toResponse(ProjectRequest project, User customer) {
        ProjectRequestResponse response = new ProjectRequestResponse();
        response.setId(project.getId());
        response.setPhotos(new ArrayList<>(project.getPhotos()));
        response.setInspirationPhotos(new ArrayList<>(project.getInspirationPhotos()));
        response.setRoughMaterials(project.getRoughMaterials());
        response.setCustomerId(project.getCustomerId());
        response.setCustomerUsername(customer == null ? "Unknown customer" : customer.getUsername());
        response.setTrade(project.getTrade());
        response.setDescription(project.getDescription());
        response.setLocation(project.getLocation());
        response.setStatus(project.getStatus());
        response.setCreatedAt(project.getCreatedAt());
        response.setQuoteCount(quoteRepository.findByProjectRequestIdOrderByIdDesc(project.getId()).size());
        return response;
    }

    private User requireCustomer(Long customerId) {
        if (customerId == null) {
            throw new IllegalArgumentException("Log in as a customer before opening a project request.");
        }
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("That customer account no longer exists. Log in again."));
        if (!"customer".equalsIgnoreCase(customer.getRole())) {
            throw new IllegalArgumentException("Only customer accounts can open project requests.");
        }
        return customer;
    }

    static List<String> validatePhotos(List<String> photos) {
        if (photos == null) return new ArrayList<>();
        if (photos.size() > 4) throw new IllegalArgumentException("Include at most four project photos.");
        for (String photo : photos) {
            if (photo == null || photo.length() > 2_000_000 || !photo.startsWith("data:image/jpeg;base64,"))
                throw new IllegalArgumentException("Each project photo must be a JPEG of at most 2 MB after resizing.");
            try {
                byte[] bytes = java.util.Base64.getDecoder().decode(photo.substring(23));
                if (bytes.length < 3 || bytes[0] != (byte) 0xff || bytes[1] != (byte) 0xd8 || bytes[2] != (byte) 0xff)
                    throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("A project photo is invalid. Remove it and choose the image again.");
            }
        }
        return new ArrayList<>(photos);
    }

    private String requireTrade(String trade) {
        if (trade == null || trade.isBlank()) {
            throw new IllegalArgumentException("Choose a trade category for the work.");
        }
        String trimmed = trade.trim();
        if (!TRADES.contains(trimmed)) {
            throw new IllegalArgumentException("Choose one of the supported trades: " + String.join(", ", TRADES) + ".");
        }
        return trimmed;
    }

    private String requireDescription(String description) {
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Describe the work you want done.");
        }
        String trimmed = description.trim();
        if (trimmed.length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException("Keep the description to " + MAX_DESCRIPTION + " characters or fewer.");
        }
        return trimmed;
    }

    private String requireLocation(String location) {
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("Enter the ZIP code where the work will happen.");
        }
        String trimmed = location.trim();
        if (!trimmed.matches("\\d{5}")) {
            throw new IllegalArgumentException("Enter a 5 digit ZIP code, for example 16057.");
        }
        return trimmed;
    }
}
