package com.taskscheduler.mail.mapper;

import com.taskscheduler.mail.dto.inbox.InboxDto;
import com.taskscheduler.mail.entity.InboxMessage;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface InboxMessageMapper {

    InboxDto toDto(InboxMessage entity);
}
