package com.taskscheduler.summarization.exception;

public class OutboxMessageNotFoundException extends RuntimeException {
    public OutboxMessageNotFoundException(String message) { super(message); }
}
