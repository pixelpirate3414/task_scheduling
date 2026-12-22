package com.taskscheduler.mail.exception;

public class EmailMessageNotFoundException extends RuntimeException {
    public EmailMessageNotFoundException(String message) {
        super(message);
    }
}
