package com.taskscheduler.mail.service.email.impl;

import com.taskscheduler.mail.dto.email.CreateEmail;
import com.taskscheduler.mail.dto.email.EmailDto;
import com.taskscheduler.mail.dto.email.SendEmail;
import com.taskscheduler.mail.exception.EmailMessageNotFoundException;
import com.taskscheduler.mail.mapper.EmailMessageMapper;
import com.taskscheduler.mail.repository.EmailMessageRepository;
import com.taskscheduler.mail.service.email.EmailService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private final EmailMessageRepository emailMessageRepository;
    private final EmailMessageMapper mapper;
    private final JavaMailSender mailSender;

    @Override
    @Transactional
    public EmailDto createNewOrReturnExisting(CreateEmail request) {
        return mapper.toDto(emailMessageRepository.saveOrReturnExisting(
                request.idempotencyKey(),
                request.senderEmail(),
                request.recipientEmail(),
                request.emailType().name(),
                request.subject(),
                request.payload()
        ));
    }

    @Override
    public void send(SendEmail request) throws MessagingException {
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());

        helper.setFrom(request.senderEmail());
        helper.setTo(request.recipientMail());
        helper.setSubject(request.subject());
        helper.setText(request.text(), request.isHtml());

        mailSender.send(mimeMessage);
    }
}
