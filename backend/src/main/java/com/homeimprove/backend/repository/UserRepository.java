package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Database access for the users table (customers and contractors).
 *
 * Spring Data JPA writes the SQL from each method name, always with bound
 * parameters, so user input is never pasted into a query:
 * <ul>
 *   <li>{@code findByUsernameIgnoreCase} / {@code findByEmailIgnoreCase}: log in with either one</li>
 *   <li>{@code existsBy...}: refuse a sign-up whose username or email is already taken</li>
 *   <li>{@code findByRoleAndTrade}: the candidate list for matching</li>
 * </ul>
 */
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    Optional<User> findByUsernameIgnoreCase(String username);
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findByRoleAndTrade(String role, String trade);

    /** Sets only the workmanship columns, leaving the rest of the profile untouched. */
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value =
            "UPDATE users SET workmanship_score = :score, workmanship_notes = :notes WHERE id = :id", nativeQuery = true)
    int saveWorkmanship(@org.springframework.data.repository.query.Param("id") Long id,
                        @org.springframework.data.repository.query.Param("score") Integer score,
                        @org.springframework.data.repository.query.Param("notes") String notes);
}
