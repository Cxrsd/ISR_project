package app.planner.domain;

import jakarta.persistence.*;

@Entity
@Table(indexes = @Index(name = "ux_geocode_query", columnList = "query", unique = true))
public class GeocodeCache {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 512, unique = true)
    private String query;

    @Column(nullable = false)
    private Double lat;

    @Column(nullable = false)
    private Double lng;

    public GeocodeCache() {}
    public GeocodeCache(String query, Double lat, Double lng) {
        this.query = query; this.lat = lat; this.lng = lng;
    }

    public Long getId() { return id; }
    public String getQuery() { return query; }
    public void setQuery(String query) { this.query = query; }
    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }
    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
}
