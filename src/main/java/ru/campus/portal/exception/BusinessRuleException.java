package ru.campus.portal.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class BusinessRuleException extends ResponseStatusException {
    public BusinessRuleException(String reason) { super(HttpStatus.CONFLICT, reason); }
}
