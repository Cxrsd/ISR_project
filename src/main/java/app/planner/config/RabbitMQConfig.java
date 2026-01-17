package app.planner.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    // OCR
    public static final String OCR_QUEUE = "ocr.processing.queue";
    public static final String OCR_EXCHANGE = "ocr.exchange";
    public static final String OCR_ROUTING_KEY = "ocr.process";

    // Routes
    public static final String ROUTE_QUEUE = "route.processing.queue";
    public static final String ROUTE_EXCHANGE = "route.exchange";
    public static final String ROUTE_ROUTING_KEY = "route.calculate";

    // Orders
    public static final String ORDER_EXCHANGE = "orders.exchange";
    public static final String ORDER_NEW_QUEUE = "orders.new.queue";
    public static final String ORDER_NEW_ROUTING_KEY = "orders.new";
    public static final String ORDER_ASSIGNED_QUEUE = "orders.assigned.queue";
    public static final String ORDER_ASSIGNED_ROUTING_KEY = "orders.assigned";
    public static final String ORDER_STATUS_QUEUE = "orders.status.queue";
    public static final String ORDER_STATUS_ROUTING_KEY = "orders.status";

    // OCR beans
    @Bean
    public Queue ocrQueue() {
        return new Queue(OCR_QUEUE, true);
    }

    @Bean
    public TopicExchange ocrExchange() {
        return new TopicExchange(OCR_EXCHANGE);
    }

    @Bean
    public Binding ocrBinding(Queue ocrQueue, TopicExchange ocrExchange) {
        return BindingBuilder.bind(ocrQueue).to(ocrExchange).with(OCR_ROUTING_KEY);
    }

    // Route beans
    @Bean
    public Queue routeQueue() {
        return new Queue(ROUTE_QUEUE, true);
    }

    @Bean
    public TopicExchange routeExchange() {
        return new TopicExchange(ROUTE_EXCHANGE);
    }

    @Bean
    public Binding routeBinding(Queue routeQueue, TopicExchange routeExchange) {
        return BindingBuilder.bind(routeQueue).to(routeExchange).with(ROUTE_ROUTING_KEY);
    }

    // Order beans
    @Bean
    public TopicExchange orderExchange() {
        return new TopicExchange(ORDER_EXCHANGE);
    }

    @Bean
    public Queue orderNewQueue() {
        return new Queue(ORDER_NEW_QUEUE, true);
    }

    @Bean
    public Binding orderNewBinding(Queue orderNewQueue, TopicExchange orderExchange) {
        return BindingBuilder.bind(orderNewQueue).to(orderExchange).with(ORDER_NEW_ROUTING_KEY);
    }

    @Bean
    public Queue orderAssignedQueue() {
        return new Queue(ORDER_ASSIGNED_QUEUE, true);
    }

    @Bean
    public Binding orderAssignedBinding(Queue orderAssignedQueue, TopicExchange orderExchange) {
        return BindingBuilder.bind(orderAssignedQueue).to(orderExchange).with(ORDER_ASSIGNED_ROUTING_KEY);
    }

    @Bean
    public Queue orderStatusQueue() {
        return new Queue(ORDER_STATUS_QUEUE, true);
    }

    @Bean
    public Binding orderStatusBinding(Queue orderStatusQueue, TopicExchange orderExchange) {
        return BindingBuilder.bind(orderStatusQueue).to(orderExchange).with(ORDER_STATUS_ROUTING_KEY);
    }

    // JSON converter
    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        return template;
    }
}
