package com.l3water.connector;

import com.l3water.domain.event.Event;

import java.util.List;

public interface EventConnector {

    boolean supports(DataSourceDescriptor descriptor);

    List<Event> search(EventQuery query);

    long count(EventQuery query);
}
