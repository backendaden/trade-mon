package com.homeimprove.backend.service;

import com.homeimprove.backend.model.MatchResult;
import com.homeimprove.backend.model.MatchRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@org.junit.jupiter.api.Tag("matching-scoring")
class MatchReportServiceTest {

    @TempDir
    Path folder;

    private MatchResult result(int rank, String name, double score, String explanation) {
        MatchResult r = new MatchResult();
        r.setRank(rank);
        r.setContractorId((long) rank);
        r.setUsername(name);
        r.setMatchScore(score);
        r.setDistanceMiles(4.2);
        r.setExperienceYears(8);
        r.setAverageRating(4.5);
        r.setReviewCount(6);
        r.setAcceptedJobs(2);
        r.setMatchedSkills(List.of("Roofing", "Gutters"));
        Map<String, Double> pts = new LinkedHashMap<>();
        pts.put("distance", 20.0);
        pts.put("skills", 15.0);
        pts.put("experience", 10.0);
        pts.put("rating", 12.0);
        pts.put("trackRecord", 2.0);
        r.setScoreContributions(pts);
        r.setExplanation(explanation);
        return r;
    }

    private MatchRun run(String id) {
        return new MatchRun(id, "2026-11-12T10:00:00Z", "Plumbing", "16001", "Leaking pipe", 25, "score",
                MatchWeights.defaults().asMap(), MatchWeights.defaults().asMap(), MatchWeights.defaults().importanceMap(),
                "2026-12-01", 0, true, 5, 3, 0, false,
                List.of("Found 5 Plumbing contractors on TRADE-MON.", "Ranked 2 contractors by overall match score."),
                List.of(result(1, "dave_plumbing", 81.5, "Ranked #1, with a comma, and \"quotes\"."),
                        result(2, "=evil()", 60.0, "Ranked #2.")));
    }

    @Test
    void savesARunAndReadsItBackForTheSameUser() {
        MatchReportService service = new MatchReportService(folder.toString());
        service.save(run("aaaa1111"), 7L);

        List<MatchReportService.RunSummary> history = service.history(7L, 10);

        assertEquals(1, history.size());
        assertEquals("aaaa1111", history.get(0).runId());
        assertEquals(2, history.get(0).contractors());
        assertEquals("dave_plumbing", history.get(0).topContractor());
        assertEquals(81.5, history.get(0).topScore(), 0.001);
    }

    @Test
    void aUserNeverSeesAnotherUsersRuns() {
        MatchReportService service = new MatchReportService(folder.toString());
        service.save(run("aaaa1111"), 7L);

        assertTrue(service.history(8L, 10).isEmpty());
        assertNull(service.exportCsv(8L, "aaaa1111"));
        assertNull(service.readReport(8L, "aaaa1111"));
        assertTrue(service.history(null, 10).isEmpty());
    }

    @Test
    void theCsvExportKeepsCommasAndQuotesAndBlocksSpreadsheetFormulas() {
        MatchReportService service = new MatchReportService(folder.toString());
        service.save(run("aaaa1111"), 7L);

        String csv = service.exportCsv(7L, "aaaa1111");

        assertTrue(csv.startsWith("runId,createdAt,userId"));
        assertTrue(csv.contains("\"Ranked #1, with a comma, and \"\"quotes\"\".\""));
        assertTrue(csv.contains("'=evil()"), "a cell starting with = must not be a live formula");
    }

    @Test
    void theTextReportListsEveryStepAndEveryContractor() {
        MatchReportService service = new MatchReportService(folder.toString());
        service.save(run("aaaa1111"), 7L);

        String report = service.readReport(7L, "aaaa1111");

        assertTrue(report.contains("TRADE-MON MATCH REPORT"));
        assertTrue(report.contains("1. Found 5 Plumbing contractors on TRADE-MON."));
        assertTrue(report.contains("dave_plumbing"));
        assertTrue(report.contains("81.5"));
    }

    @Test
    void historyIsNewestFirstAndLimited() {
        MatchReportService service = new MatchReportService(folder.toString());
        MatchRun older = run("aaaa1111");
        MatchRun newer = new MatchRun("bbbb2222", "2026-11-12T11:00:00Z", older.trade(), older.zip(), null, null,
                "score", older.requestedWeights(), older.appliedWeights(), older.importance(), null, 0, false, 1, 1, 0, false,
                List.of("Found 1."), List.of(result(1, "kellerelectric", 70, "Ranked #1.")));
        service.save(older, 7L);
        service.save(newer, 7L);

        assertEquals("bbbb2222", service.history(7L, 10).get(0).runId());
        assertEquals(1, service.history(7L, 1).size());
    }

    @Test
    void aRunIdThatIsNotOurFormatIsRejectedSoNoOtherFileIsReachable() {
        MatchReportService service = new MatchReportService(folder.toString());
        assertThrows(IllegalArgumentException.class, () -> service.exportCsv(7L, "../../etc/passwd"));
        assertThrows(IllegalArgumentException.class, () -> service.readReport(7L, "report"));
    }

    @Test
    void anEmptyFolderHasNoHistory() throws Exception {
        MatchReportService service = new MatchReportService(folder.resolve("nothing-here").toString());
        assertTrue(service.history(7L, 10).isEmpty());
        assertTrue(Files.notExists(folder.resolve("nothing-here")));
    }

    @Test
    void csvLinesAreParsedBackExactly() {
        String[] cells = MatchReportService.parseCsvLine("a,\"b,c\",\"say \"\"hi\"\"\",");
        assertEquals(4, cells.length);
        assertEquals("b,c", cells[1]);
        assertEquals("say \"hi\"", cells[2]);
        assertEquals("", cells[3]);
    }
}
