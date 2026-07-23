package com.jhabindra.research.experimentrunner.client;

import java.net.URI;
import java.time.Instant;

public record HttpResponseData(
        URI uri,
        int statusCode,
        String body,
        Instant receivedAt) {
}
