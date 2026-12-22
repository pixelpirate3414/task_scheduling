package com.taskscheduler.mail.util;

import com.taskscheduler.mail.dto.report.MailData;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.util.Locale;

@Component
@RequiredArgsConstructor
public class EmailUtils {

    private final SpringTemplateEngine templateEngine;

    public String generateHtml(MailData mailData) {
        Context context = new Context(Locale.forLanguageTag("ru"));
        context.setVariable("mailData", mailData);

        return templateEngine.process("report", context);
    }

    public String generateIdempotencyKey(String recipientEmail, String periodStart, String periodEnd) {
        return "%s:%s-%s".formatted(recipientEmail, periodStart, periodEnd);
    }
}
