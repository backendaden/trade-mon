package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.ContractorTimeOff;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Database access for a contractor's days off and vacations (contractor_time_off): one row per
 * contractor per date, with create, read, update and delete.
 */
@Repository
public class ContractorTimeOffRepository {
    private final JdbcClient db;
    private static final RowMapper<ContractorTimeOff> ROW = (rs, row) ->
            new ContractorTimeOff(rs.getLong("contractor_id"), rs.getObject("off_date", LocalDate.class));

    public ContractorTimeOffRepository(JdbcClient db) { this.db = db; }

    public List<ContractorTimeOff> findByContractorId(Long id) {
        return db.sql("SELECT * FROM contractor_time_off WHERE contractor_id = ? ORDER BY off_date")
                .param(id).query(ROW).list();
    }

    public Optional<ContractorTimeOff> find(Long id, LocalDate date) {
        return db.sql("SELECT * FROM contractor_time_off WHERE contractor_id = ? AND off_date = ?")
                .params(id, date).query(ROW).optional();
    }

    public int insert(ContractorTimeOff day) {
        return db.sql("""
                INSERT INTO contractor_time_off (contractor_id, off_date) VALUES (?, ?)
                ON CONFLICT (contractor_id, off_date) DO NOTHING
                """).params(day.contractorId(), day.offDate()).update();
    }

    public int update(Long id, LocalDate oldDate, LocalDate newDate) {
        return db.sql("UPDATE contractor_time_off SET off_date = ? WHERE contractor_id = ? AND off_date = ?")
                .params(newDate, id, oldDate).update();
    }

    public int delete(Long id, LocalDate date) {
        return db.sql("DELETE FROM contractor_time_off WHERE contractor_id = ? AND off_date = ?")
                .params(id, date).update();
    }
}
