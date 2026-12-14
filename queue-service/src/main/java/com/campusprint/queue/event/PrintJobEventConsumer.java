package com.campusprint.queue.event;

import com.campusprint.queue.service.QueueService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PrintJobEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(PrintJobEventConsumer.class);

    private final QueueService queueService;
    private final ObjectMapper objectMapper;

    public PrintJobEventConsumer(QueueService queueService, ObjectMapper objectMapper) {
        this.queueService = queueService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
            topics = "${campusprint.kafka.topics.print-jobs:print-jobs}",
            groupId = "${spring.kafka.consumer.group-id:queue-service-group}"
    )
    public void consumePrintJobCreated(String payload) {
        try {
            PrintJobCreatedEvent event = objectMapper.readValue(payload, PrintJobCreatedEvent.class);
            queueService.enqueuePrintJob(event);
        } catch (JsonProcessingException ex) {
            log.error("Discarding malformed PrintJobCreatedEvent payload: {}", payload, ex);
        }
    }
}
