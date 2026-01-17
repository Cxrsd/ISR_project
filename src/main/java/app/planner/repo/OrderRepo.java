package app.planner.repo;

import app.planner.domain.Order;
import app.planner.domain.Order.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrderRepo extends JpaRepository<Order, Long> {

    List<Order> findByStatusOrderByCreatedAtAsc(OrderStatus status);

    List<Order> findByStatusInOrderByCreatedAtAsc(List<OrderStatus> statuses);

    List<Order> findByExecutorIdAndStatusOrderByCreatedAtAsc(Long executorId, OrderStatus status);

    List<Order> findByExecutorIdOrderByCreatedAtDesc(Long executorId);

    List<Order> findByStatusInOrderByCreatedAtDesc(List<OrderStatus> statuses);

    long countByStatus(OrderStatus status);
}
