package com.taskscheduler.mail.exception;

public class InboxMessageNotFoundException extends RuntimeException {
    public InboxMessageNotFoundException(String message) { super(message); }
}
