package com.taskscheduler.summarization.exception;

public class InvalidLlmResponseException extends RuntimeException {
    public InvalidLlmResponseException(String message) { super(message); }
}
