package com.jhabindra.research.experimentrunner.config;

public class ServiceEndpoint {

    private String baseUrl;

    public ServiceEndpoint() {
    }

    public ServiceEndpoint(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }
}
