package ru.campus.portal.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ResourceNotFoundException extends ResponseStatusException {
    public ResourceNotFoundException() { this(null); }
    public ResourceNotFoundException(String reason) { super(HttpStatus.NOT_FOUND, reason); }
}
