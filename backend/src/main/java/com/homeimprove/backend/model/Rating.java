package com.homeimprove.backend.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Table;

/**
 * A customer's 1 to 5 star rating of a contractor, with an optional comment (ratings). One per
 * customer and contractor pair, and only allowed after that contractor completed a job for the
 * customer (enforced in RatingService).
 */
@Entity
@Table(name = "ratings")
public class Rating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "id", nullable = false)
    private Long id;

    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "contractor_id", nullable = false)
    private Long contractorId;
    @JdbcTypeCode(SqlTypes.INTEGER)
    @Column(name = "customer_id", nullable = false)
    private Long customerId;
    @Column(name = "stars", nullable = false)
    private Integer stars;
    @Column(name = "comment", nullable = true, length = 1000)
    private String comment;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getContractorId() { return contractorId; }
    public void setContractorId(Long contractorId) { this.contractorId = contractorId; }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    public Integer getStars() { return stars; }
    public void setStars(Integer stars) { this.stars = stars; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
}
