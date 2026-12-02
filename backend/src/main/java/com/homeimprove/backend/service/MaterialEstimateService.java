package com.homeimprove.backend.service;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.repository.MaterialEstimateRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Material estimates: validation, totals, visibility and deletion.
 *
 * Each line is checked (name 1 to 100 characters, quantity above 0 with up to three
 * decimals, unit cost $0 to $1,000,000 with cents) and the server works out every
 * line total and the overall total itself, so a client cannot send a wrong total.
 * Customers see estimates on their own projects; contractors see and delete their own.
 */
@Service
public class MaterialEstimateService {
    private final MaterialEstimateRepository estimates;
    private final UserRepository users;
    private final ProjectRequestService projects;

    public MaterialEstimateService(MaterialEstimateRepository estimates, UserRepository users,
                                   ProjectRequestService projects) {
        this.estimates = estimates;
        this.users = users;
        this.projects = projects;
    }

    private User requireContractor(Long userId) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in again to submit an estimate.");
        User user = users.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That account no longer exists. Log in again."));
        if (!"contractor".equalsIgnoreCase(user.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only contractors can submit material estimates.");
        }
        return user;
    }

    @Transactional(readOnly = true)
    public List<MaterialEstimateViewResponse> visibleEstimates(Long userId) {
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Log in to view material estimates.");
        }
        var user = users.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That account no longer exists. Log in again."));
        List<MaterialEstimate> visible;
        if ("customer".equalsIgnoreCase(user.getRole())) {
            visible = estimates.findForProjectOwner(userId);
        } else if ("contractor".equalsIgnoreCase(user.getRole())) {
            visible = estimates.findByContractorIdOrderByCreatedAtDescIdDesc(userId);
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account cannot view material estimates.");
        }
        return visible.stream().map(MaterialEstimateViewResponse::from).toList();
    }

    public List<ProjectRequestResponse> availableProjects(Long userId) {
        return projects.findOpenForContractor(requireContractor(userId).getId());
    }

    @Transactional
    public MaterialEstimate submit(Long userId, MaterialEstimateRequest request) {
        User contractor = requireContractor(userId);
        if (request == null || request.projectRequestId() == null) {
            throw new IllegalArgumentException("Choose a project.");
        }
        ProjectRequest project = projects.requireOpenProject(request.projectRequestId());
        if (contractor.getTrade() == null || !contractor.getTrade().equals(project.getTrade())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Choose an open project in your trade.");
        }
        return saveMaterials(estimateFor(contractor, project), request);
    }

    private MaterialEstimate estimateFor(User contractor, ProjectRequest project) {
        MaterialEstimate estimate = new MaterialEstimate();
        estimate.setContractorId(contractor.getId());
        estimate.setProjectRequestId(project.getId());
        return estimate;
    }

    @Transactional
    public MaterialEstimate update(Long userId, Long estimateId, MaterialEstimateRequest request) {
        User contractor = requireContractor(userId);
        MaterialEstimate estimate = estimates.findById(estimateId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "That estimate no longer exists."));
        if (!contractor.getId().equals(estimate.getContractorId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only edit your own estimates.");
        }
        if (request == null || !estimate.getProjectRequestId().equals(request.projectRequestId())) {
            throw new IllegalArgumentException("An estimate cannot be moved to another project.");
        }
        projects.requireOpenProject(estimate.getProjectRequestId());
        return saveMaterials(estimate, request);
    }

    private MaterialEstimate saveMaterials(MaterialEstimate estimate, MaterialEstimateRequest request) {
        if (request.materials() == null || request.materials().isEmpty() || request.materials().size() > 100) {
            throw new IllegalArgumentException("Include between 1 and 100 materials.");
        }
        var items = new java.util.ArrayList<MaterialEstimateItem>();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (var material : request.materials()) {
            if (material == null || material.name() == null || material.name().isBlank()
                    || material.name().trim().length() > 100) {
                throw new IllegalArgumentException("Each material needs a name of 1 to 100 characters.");
            }
            BigDecimal quantity = material.quantity();
            BigDecimal cost = material.unitCost();
            if (quantity == null || quantity.signum() <= 0 || quantity.compareTo(new BigDecimal("1000000")) > 0
                    || quantity.stripTrailingZeros().scale() > 3) {
                throw new IllegalArgumentException("Quantities must be greater than zero, at most 1,000,000, with up to three decimal places.");
            }
            if (cost == null || cost.signum() < 0 || cost.compareTo(new BigDecimal("1000000")) > 0
                    || cost.stripTrailingZeros().scale() > 2) {
                throw new IllegalArgumentException("Unit costs must be from $0 to $1,000,000, with up to two decimal places.");
            }
            String description = material.description() == null ? null : material.description().trim();
            if (description != null && description.length() > 1000) {
                throw new IllegalArgumentException("Keep descriptions to 1,000 characters or fewer.");
            }
            // Round each line to cents before adding, matching the existing form.
            total = total.add(quantity.multiply(cost).setScale(2, RoundingMode.HALF_UP));
            if (total.compareTo(new BigDecimal("999999999999.99")) > 0) {
                throw new IllegalArgumentException("The estimated total is too large. Reduce the amounts.");
            }
            items.add(new MaterialEstimateItem(material.name().trim(), quantity, cost, description));
        }
        estimate.getMaterials().clear();
        estimate.getMaterials().addAll(items);
        estimate.setTotalCost(total);
        return estimates.saveAndFlush(estimate);
    }

    /** The contractor deletes one of their own estimates while the project is still open. */
    @Transactional
    public void delete(Long userId, Long estimateId) {
        User contractor = requireContractor(userId);
        MaterialEstimate estimate = estimates.findById(estimateId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "That estimate no longer exists."));
        if (!contractor.getId().equals(estimate.getContractorId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only delete your own estimates.");
        }
        projects.requireOpenProject(estimate.getProjectRequestId());
        estimates.delete(estimate);
    }
}
