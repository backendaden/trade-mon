package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.MatchResult;
import com.homeimprove.backend.service.MatchingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/match")
public class MatchController {

    @Autowired
    private MatchingService matchingService;

    @GetMapping
    public List<MatchResult> getMatches(
        @RequestParam String trade,
        @RequestParam String zip
    ) {
        return matchingService.findMatches(trade, zip);
    }
}