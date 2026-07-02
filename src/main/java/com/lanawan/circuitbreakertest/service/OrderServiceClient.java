package com.lanawan.circuitbreakertest.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service // Говорим Spring, что это его компонент (бин)
public class OrderServiceClient {

    private final RestTemplate restTemplate = new RestTemplate();
    private String baseUrl = "http://localhost:8080";

    // Метод для динамической смены URL (понадобится в тесте для WireMock)
    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    // Аннотация связывает этот метод с настройками 'orderServiceBreaker' из application.yaml
    @CircuitBreaker(name = "orderServiceBreaker", fallbackMethod = "fallbackGetOrderDetails")
    public String getOrderDetails(String orderId) {
        return restTemplate.getForObject(baseUrl + "/orders/" + orderId, String.class);
    }

    // Резервный метод (Fallback), срабатывает при ошибках 500 или когда цепь OPEN
    public String fallbackGetOrderDetails(String orderId, Throwable t) {
        return "{\"status\": \"FALLBACK_MODE\", \"message\": \"Сервис временно недоступен. Попробуйте позже.\"}";
    }
}
