package com.taskscheduler.mail.service.email;

import com.taskscheduler.mail.dto.email.CreateEmail;
import com.taskscheduler.mail.dto.email.EmailDto;
import com.taskscheduler.mail.dto.email.SendEmail;
import jakarta.mail.MessagingException;

public interface EmailService {
    EmailDto createNewOrReturnExisting(CreateEmail request);

    void send(SendEmail request) throws MessagingException;
}
