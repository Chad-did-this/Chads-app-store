package com.chads.localvpn.data;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

final class ActivityLogEntry {

    private final String timestamp = OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    private final String eventType;
    private final String eventDetails;
    private final Long sessionGenerationId;

    ActivityLogEntry(String eventType, String eventDetails, Long sessionGenerationId) {

        this.eventType = sanitizeLogField(eventType);
        this.eventDetails = sanitizeLogField(eventDetails);
        this.sessionGenerationId = sessionGenerationId;
    }

    private static String sanitizeLogField(String text) {

        return text == null ? "" : text.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", " ");
    }

    String formatActivityLogEntry(boolean includeDestinationDetails) {

        String sessionTag = sessionGenerationId == null ? "" : "session=" + sessionGenerationId + " ";
        String details = includeDestinationDetails ? eventDetails : "[details hidden]";
        return timestamp + " " + eventType + " " + sessionTag + details;
    }
}
