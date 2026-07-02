package com.lanawan.circuitbreakertest.service;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest // Запускает контекст Spring Boot для теста
@WireMockTest   // Поднимает WireMock локально
public class CircuitBreakerTest {

    @Autowired
    private OrderServiceClient client;

    @Autowired
    private CircuitBreakerRegistry registry; // Spring создаст реестр на основе yaml-файла

    private CircuitBreaker circuitBreaker;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wmRuntimeInfo) {
        // Подставляем клиенту динамический URL и порт работающего WireMock сервера
        client.setBaseUrl(wmRuntimeInfo.getHttpBaseUrl());
        // Получаем наш предохранитель из реестра Spring по имени
        this.circuitBreaker = registry.circuitBreaker("orderServiceBreaker");
        // Сбрасываем состояние перед каждым тестом (чтобы тесты были изолированы)
        this.circuitBreaker.reset();
    }

    @Test
    void testCircuitBreakerFlow() throws InterruptedException {
        // Начальное состояние должно быть CLOSED
        assertEquals(CircuitBreaker.State.CLOSED, circuitBreaker.getState());

        // 1. Настраиваем WireMock на ОШИБКИ (500 Server Error)
        stubFor(get(urlEqualTo("/orders/123"))
                .willReturn(aResponse().withStatus(500)));

        // Делаем 5 ошибочных вызовов (как настроено в yaml)
        for (int i = 0; i < 5; i++) {
            String fallbackResponse = client.getOrderDetails("123");
            assertTrue(fallbackResponse.contains("FALLBACK_MODE"));
        }

        // 2. Проверяем, что Circuit Breaker перешел в состояние OPEN
        assertEquals(CircuitBreaker.State.OPEN, circuitBreaker.getState());

        // 3. Проверяем, что в состоянии OPEN запросы блокируются на клиенте и не идут в WireMock
        verify(5, getRequestedFor(urlEqualTo("/orders/123"))); // Было ровно 5 реальных сетевых вызовов
        client.getOrderDetails("123"); // 6-й вызов
        verify(5, getRequestedFor(urlEqualTo("/orders/123"))); // Счетчик в WireMock остался равен 5!

        // 4. Тестируем восстановление (переход в HALF-OPEN)
        Thread.sleep(2001); // Ожидаем время из конфига (waitDurationInOpenState)

        client.getOrderDetails("123"); // Триггерный запрос для проверки сети

        assertEquals(CircuitBreaker.State.HALF_OPEN, circuitBreaker.getState());
    }
}
