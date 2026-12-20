package ru.campus.portal.exception;

public class ConflictException extends BusinessRuleException {
    public ConflictException() { this(null); }
    public ConflictException(String reason) { super(reason); }
}
