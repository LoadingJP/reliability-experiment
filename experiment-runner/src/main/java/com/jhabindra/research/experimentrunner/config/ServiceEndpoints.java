package com.jhabindra.research.experimentrunner.config;

public class ServiceEndpoints {

    private ServiceEndpoint fraud = new ServiceEndpoint("http://localhost:8081");
    private ServiceEndpoint payment = new ServiceEndpoint("http://localhost:8080");
    private ServiceEndpoint eventConsumer = new ServiceEndpoint("http://localhost:8082");

    public ServiceEndpoint getFraud() {
        return fraud;
    }

    public void setFraud(ServiceEndpoint fraud) {
        this.fraud = fraud;
    }

    public ServiceEndpoint getPayment() {
        return payment;
    }

    public void setPayment(ServiceEndpoint payment) {
        this.payment = payment;
    }

    public ServiceEndpoint getEventConsumer() {
        return eventConsumer;
    }

    public void setEventConsumer(ServiceEndpoint eventConsumer) {
        this.eventConsumer = eventConsumer;
    }
}
