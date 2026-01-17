package app.planner.service;

import app.planner.config.RabbitMQConfig;
import app.planner.dto.RouteMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/**
 * Сервис для отправки задач расчёта маршрутов в очередь RabbitMQ
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RouteMessageProducer {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Отправляет задачу на расчёт маршрута в очередь
     *
     * @param message сообщение с данными для расчёта маршрута
     */
    public void sendRouteTask(RouteMessage message) {
        log.info("Отправка задачи расчёта маршрута в очередь: planId={}, addressCount={}",
                message.getPlanId(), message.getAddresses() != null ? message.getAddresses().size() : 0);

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.ROUTE_EXCHANGE,
                RabbitMQConfig.ROUTE_ROUTING_KEY,
                message
        );

        log.info("Задача расчёта маршрута успешно отправлена в очередь");
    }
}
