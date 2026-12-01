package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.ContractorAvailability;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.sql.Types;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

/**
 * Database access for a contractor's weekly working hours (contractor_availability):
 * one row per contractor per day, with create, read, update and delete.
 * Inserts use ON CONFLICT so two requests for the same day cannot create a duplicate.
 */
@Repository
public class ContractorAvailabilityRepository {
    private final JdbcClient db;
    private static final RowMapper<ContractorAvailability> ROW = (rs, row) ->
            new ContractorAvailability(rs.getLong("contractor_id"), rs.getString("day_of_week"),
                    rs.getBoolean("is_available"), rs.getObject("start_time", LocalTime.class),
                    rs.getObject("end_time", LocalTime.class));

    public ContractorAvailabilityRepository(JdbcClient db) { this.db = db; }

    public List<ContractorAvailability> findByContractorId(Long id) {
        return db.sql("""
                SELECT * FROM contractor_availability WHERE contractor_id = ?
                ORDER BY CASE day_of_week WHEN 'mon' THEN 1 WHEN 'tue' THEN 2 WHEN 'wed' THEN 3
                    WHEN 'thu' THEN 4 WHEN 'fri' THEN 5 WHEN 'sat' THEN 6 ELSE 7 END
                """).param(id).query(ROW).list();
    }

    public Optional<ContractorAvailability> find(Long id, String day) {
        return db.sql("SELECT * FROM contractor_availability WHERE contractor_id = ? AND day_of_week = ?")
                .params(id, day).query(ROW).optional();
    }

    /** ON CONFLICT makes duplicate detection atomic, including concurrent requests. */
    public int insert(ContractorAvailability slot) {
        return values(db.sql("""
                INSERT INTO contractor_availability
                    (contractor_id, day_of_week, is_available, start_time, end_time)
                VALUES (:owner, :day, :available, :start, :end)
                ON CONFLICT (contractor_id, day_of_week) DO NOTHING
                """), slot).update();
    }

    public int update(ContractorAvailability slot) {
        return values(db.sql("""
                UPDATE contractor_availability SET is_available = :available, start_time = :start, end_time = :end
                WHERE contractor_id = :owner AND day_of_week = :day
                """), slot).update();
    }

    private JdbcClient.StatementSpec values(JdbcClient.StatementSpec sql, ContractorAvailability slot) {
        return sql.param("owner", slot.contractorId()).param("day", slot.dayOfWeek())
                .param("available", slot.isAvailable()).param("start", slot.startTime(), Types.TIME)
                .param("end", slot.endTime(), Types.TIME);
    }

    public int delete(Long id, String day) {
        return db.sql("DELETE FROM contractor_availability WHERE contractor_id = ? AND day_of_week = ?")
                .params(id, day).update();
    }
}
