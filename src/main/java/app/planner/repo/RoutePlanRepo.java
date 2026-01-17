package app.planner.repo;

import app.planner.domain.RoutePlan;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoutePlanRepo extends JpaRepository<RoutePlan, Long> {}
