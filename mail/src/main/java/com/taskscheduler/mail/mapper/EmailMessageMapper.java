package com.taskscheduler.mail.mapper;

import com.taskscheduler.mail.dto.email.EmailDto;
import com.taskscheduler.mail.entity.EmailMessage;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface EmailMessageMapper {

    EmailDto toDto(EmailMessage entity);
}
