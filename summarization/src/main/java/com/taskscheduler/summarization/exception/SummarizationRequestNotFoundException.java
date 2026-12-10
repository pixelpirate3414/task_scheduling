package com.taskscheduler.summarization.exception;

public class SummarizationRequestNotFoundException extends RuntimeException {
    public SummarizationRequestNotFoundException(Long id) { super("Summarization request not found: id=" + id); }
}
