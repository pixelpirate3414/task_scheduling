package com.taskscheduler.summarization.exception;

public class LlmProviderException extends RuntimeException {
    public LlmProviderException(String message, Throwable cause) { super(message, cause); }
}
