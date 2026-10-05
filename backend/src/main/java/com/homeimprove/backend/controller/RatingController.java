package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.repository.RatingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/ratings")
public class RatingController {

    @Autowired
    private RatingRepository ratingRepository;

    @PostMapping
    public Rating submitRating(@RequestBody Rating newRating) {
        return ratingRepository.save(newRating);
    }
}