package app.planner.service;

import java.util.Optional;

public interface Geocoder {
    Optional<Point> geocode(String address);
}