package com.jhabindra.research.experimentrunner.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public class BaseHttpClient {

    protected final String baseUrl;
    protected final Duration requestTimeout;
    protected final HttpClient httpClient;
    protected final ObjectMapper mapper;

    public BaseHttpClient(String baseUrl, Duration requestTimeout) {
        this(baseUrl, requestTimeout, HttpClient.newBuilder()
                .connectTimeout(requestTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
    }

    BaseHttpClient(String baseUrl, Duration requestTimeout, HttpClient httpClient) {
        this.baseUrl = stripTrailingSlash(baseUrl);
        this.requestTimeout = requestTimeout;
        this.httpClient = httpClient;
        this.mapper = JsonSupport.mapper();
    }

    public HttpResponseData get(String path) {
        return exchange(HttpRequest.newBuilder(uri(path)).timeout(requestTimeout).GET());
    }

    public HttpResponseData get(String path, Map<String, String> query) {
        return exchange(HttpRequest.newBuilder(uri(path, query)).timeout(requestTimeout).GET());
    }

    public HttpResponseData post(String path, Map<String, String> query) {
        return exchange(HttpRequest.newBuilder(uri(path, query))
                .timeout(requestTimeout)
                .POST(HttpRequest.BodyPublishers.noBody()));
    }

    public HttpResponseData postJson(String path, Object body, Map<String, String> headers) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                    .timeout(requestTimeout)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
            headers.forEach(builder::header);
            return exchange(builder);
        } catch (IOException ex) {
            throw new ServiceClientException("JSON_SERIALIZATION", "Unable to serialize request body", ex);
        }
    }

    public JsonNode readTree(HttpResponseData response) {
        if (response.body() == null || response.body().isBlank()) {
            return mapper.createObjectNode();
        }
        try {
            return mapper.readTree(response.body());
        } catch (IOException ex) {
            throw new ServiceClientException("JSON_PARSE", "Unable to parse JSON from " + response.uri(), ex);
        }
    }

    protected void requireSuccess(HttpResponseData response, String operation) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new ServiceClientException("HTTP_" + response.statusCode(),
                    operation + " returned HTTP " + response.statusCode() + " from " + response.uri());
        }
    }

    protected URI uri(String path) {
        return URI.create(baseUrl + normalizePath(path));
    }

    protected URI uri(String path, Map<String, String> query) {
        if (query == null || query.isEmpty()) {
            return uri(path);
        }
        Map<String, String> filtered = new LinkedHashMap<>();
        query.forEach((key, value) -> {
            if (value != null) {
                filtered.put(key, value);
            }
        });
        if (filtered.isEmpty()) {
            return uri(path);
        }
        StringBuilder builder = new StringBuilder(baseUrl).append(normalizePath(path)).append('?');
        boolean first = true;
        for (Map.Entry<String, String> entry : filtered.entrySet()) {
            if (!first) {
                builder.append('&');
            }
            first = false;
            builder.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
        }
        return URI.create(builder.toString());
    }

    private HttpResponseData exchange(HttpRequest.Builder builder) {
        HttpRequest request = builder.build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return new HttpResponseData(request.uri(), response.statusCode(), response.body(), Instant.now());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceClientException("INTERRUPTED", "Interrupted while calling " + request.uri(), ex);
        } catch (ConnectException ex) {
            throw new ServiceClientException("CONNECTION_FAILED", "Unable to connect to " + request.uri(), ex);
        } catch (IOException ex) {
            throw new ServiceClientException("IO_ERROR", "I/O error calling " + request.uri(), ex);
        }
    }

    private static String stripTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Base URL must not be blank");
        }
        String trimmed = value.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String normalizePath(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        return path.startsWith("/") ? path : "/" + path;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
