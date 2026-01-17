package app.planner.repo;

import app.planner.domain.RoutePlan;
import app.planner.domain.Stop;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface StopRepo extends JpaRepository<Stop, Long> {
    List<Stop> findByPlanOrderByOrderIndexAsc(RoutePlan plan);
    List<Stop> findByPlan(RoutePlan plan);
    List<Stop> findByPlanAndVisitedFalseOrderByOrderIndexAsc(RoutePlan plan);
}