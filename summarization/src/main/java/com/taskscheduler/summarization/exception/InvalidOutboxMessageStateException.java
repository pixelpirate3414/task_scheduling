package com.taskscheduler.summarization.exception;

public class InvalidOutboxMessageStateException extends RuntimeException {
    public InvalidOutboxMessageStateException(String message) { super(message); }
}
