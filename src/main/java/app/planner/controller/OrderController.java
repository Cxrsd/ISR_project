package app.planner.controller;

import app.planner.dto.*;
import app.planner.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    // Клиент

    @PostMapping
    public OrderDto createOrder(@RequestBody CreateOrderRequest req) {
        var order = orderService.createOrder(
                req.address(),
                req.clientNote(),
                req.clientName(),
                req.clientPhone(),
                req.preferredTimeFrom(),
                req.preferredTimeTo()
        );
        return OrderDto.fromEntity(order);
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderDto> getOrder(@PathVariable Long id) {
        return orderService.getOrder(id)
                .map(OrderDto::fromEntity)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Диспетчер

    @GetMapping("/dispatcher/new")
    public List<OrderDto> getNewOrders() {
        return orderService.getNewOrders().stream()
                .map(OrderDto::fromEntity)
                .toList();
    }

    @PostMapping("/{id}/assign")
    public OrderDto assignOrder(@PathVariable Long id, @RequestBody AssignOrderRequest req) {
        var order = orderService.assignOrder(id, req.executorId(), req.dispatcherNote());
        return OrderDto.fromEntity(order);
    }

    // Исполнитель

    @GetMapping("/executor/{executorId}/assigned")
    public List<OrderDto> getAssignedOrders(@PathVariable Long executorId) {
        return orderService.getAssignedOrders(executorId).stream()
                .map(OrderDto::fromEntity)
                .toList();
    }

    @GetMapping("/executor/{executorId}/in-progress")
    public List<OrderDto> getInProgressOrders(@PathVariable Long executorId) {
        return orderService.getInProgressOrders(executorId).stream()
                .map(OrderDto::fromEntity)
                .toList();
    }

    @GetMapping("/executor/{executorId}/all")
    public List<OrderDto> getExecutorOrders(@PathVariable Long executorId) {
        return orderService.getExecutorOrders(executorId).stream()
                .map(OrderDto::fromEntity)
                .toList();
    }

    @PostMapping("/{id}/start")
    public OrderDto startOrder(@PathVariable Long id, @RequestParam Long executorId) {
        var order = orderService.startOrder(id, executorId);
        return OrderDto.fromEntity(order);
    }

    @PostMapping("/{id}/complete")
    public OrderDto completeOrder(@PathVariable Long id,
                                  @RequestParam Long executorId,
                                  @RequestParam(required = false) String note) {
        var order = orderService.completeOrder(id, executorId, note);
        return OrderDto.fromEntity(order);
    }

    // Общее

    @GetMapping
    public List<OrderDto> getAllOrders() {
        return orderService.getAllOrders().stream()
                .map(OrderDto::fromEntity)
                .toList();
    }

    @GetMapping("/stats")
    public OrderService.OrderStats getStats() {
        return orderService.getStats();
    }

    // Маршруты

    @PostMapping("/route")
    public PlanDto createRouteFromOrders(@RequestBody CreateRouteRequest req) {
        return orderService.createRouteFromOrders(
                req.orderIds(),
                req.executorId(),
                req.startLat(),
                req.startLng()
        );
    }

    @PostMapping("/{id}/add-to-route")
    public PlanDto addOrderToRoute(@PathVariable Long id, @RequestBody AddOrderToRouteRequest req) {
        return orderService.addOrderToRoute(id, req.planId(), req.executorId());
    }
}
