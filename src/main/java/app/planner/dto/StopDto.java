package app.planner.dto;

public record StopDto(Long id, String address, Double lat, Double lng,
                      boolean visited, Integer order, String notes) {}
