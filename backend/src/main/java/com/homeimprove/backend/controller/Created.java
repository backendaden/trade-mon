package com.homeimprove.backend.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * Builds the REST response for a newly created resource: status 201 Created, a
 * Location header with the new resource's URL (one a GET request can read back),
 * and the created resource as the body.
 */
final class Created {

    private Created() {
    }

    /**
     * @param path the resource path with one {placeholder}, for example "/api/quotes/{id}"
     * @param id   the value for the placeholder
     * @param body the created resource, returned as the response body
     */
    static <T> ResponseEntity<T> at(String path, Object id, T body) {
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath().path(path).buildAndExpand(id).toUri();
        return ResponseEntity.created(location).body(body);
    }
}
