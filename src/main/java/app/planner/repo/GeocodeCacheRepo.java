package app.planner.repo;

import app.planner.domain.GeocodeCache;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface GeocodeCacheRepo extends JpaRepository<GeocodeCache, Long> {
    Optional<GeocodeCache> findByQuery(String query);
}
