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
}
