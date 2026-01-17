package app.planner.service;

import app.planner.domain.GeocodeCache;
import app.planner.repo.GeocodeCacheRepo;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

@Primary
@Service
public class NominatimGeocoder implements Geocoder {

    @Value("${external.nominatim.base-url:https://nominatim.openstreetmap.org/search}")
    private String baseUrl;

    @Value("${external.nominatim.contact:you@example.com}")
    private String contact;

    private final GeocodeCacheRepo cache;
    private final RestClient http;

    // Ограничение частоты: ~1 запрос/сек
    private static volatile long lastCallMs = 0L;

    public NominatimGeocoder(GeocodeCacheRepo cache) {
        this.cache = cache;

        // Настраиваем фабрику запросов с таймаутами (правильный способ для RestClient)
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(10));
        rf.setReadTimeout(Duration.ofSeconds(15));

        this.http = RestClient.builder()
                .requestFactory((ClientHttpRequestFactory) rf)
                .defaultHeader("User-Agent", "perm-route-planner/1.0 (" + contact + ")")
                .build();
    }

    @Override
    public Optional<Point> geocode(String address) {
        // 0) Поддержка формата "lat,lng" для тестов без внешнего сервиса
        String raw = address == null ? "" : address.trim();
        String candidate = AddressNormalizer.normalize(raw);
        if (raw.matches("^[0-9.+-]+\\s*,\\s*[0-9.+-]+$")) {
            String[] parts = raw.split(",");
            double lat = Double.parseDouble(parts[0].trim());
            double lng = Double.parseDouble(parts[1].trim());
            return Optional.of(new Point(lat, lng));
        }

        // 1) Нормализуем запрос: добавим город для качества
        String q = candidate; // уже нормализовано

        // TODO: добавить lookup по OSM ID для угловых зданий
        /**
         * ПРОБЛЕМА: В OpenStreetMap многие здания на углу улиц имеют два адреса (например, Крупской 27 / Лебедева 48).
         * В OSM они записаны с тегами addr:housenumber=27, addr:housenumber2=48, addr:street=улица Крупской,
         * addr:street2=улица Лебедева. Nominatim Search API часто не находит такие здания по вторичному адресу.
         *
         * ТЕКУЩЕЕ РЕШЕНИЕ: Используем статический маппинг в AddressNormalizer.CORNER_BUILDINGS
         *
         * ЛУЧШЕЕ РЕШЕНИЕ:
         * 1. Сначала делать поиск через Search API
         * 2. Если найдено здание, извлечь его OSM ID (например, W123456789 для way)
         * 3. Использовать Lookup API для получения всех адресных тегов:
         *    https://nominatim.openstreetmap.org/lookup?osm_ids=W123456789&format=jsonv2&addressdetails=1&extratags=1&namedetails=1
         * 4. Проверить extratags на наличие addr:housenumber2 и addr:street2
         * 5. Сохранить в кэш все варианты адресов этого здания (основной и вторичный)
         * // Либо же ручная разметка в osm.pbf
         * Это позволит динамически находить все угловые здания без ручного маппинга.
         */

        // 2) Поиск кэша
        var hit = cache.findByQuery(q);
        if (hit.isPresent()) {
            var h = hit.get();
            return Optional.of(new Point(h.getLat(), h.getLng()));
        }

        // 3) Собираем URI корректно
        // Viewbox ограничен территорией города Перми (FIXME: вылезает за пределы)
        // Формат: lon_min,lat_min,lon_max,lat_max
        String viewbox = "55.90,57.92,56.45,58.10";
        URI uri = UriComponentsBuilder.fromUriString(baseUrl)
                .queryParam("q", q)
                .queryParam("format", "json")
                .queryParam("limit", 10)  // Берём больше результатов для фильтрации
                .queryParam("addressdetails", 1)
                .queryParam("extratags", 1)  // Добавляем extratags для получения housenumber2/street2
                .queryParam("countrycodes", "ru")
                .queryParam("viewbox", viewbox)
                .queryParam("bounded", 1)
                .build()
                .encode(StandardCharsets.UTF_8)
                .toUri();

        // 4) Троттлинг + ретраи
        throttle();
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                JsonNode arr = http.get()
                        .uri(uri)
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(JsonNode.class);

                if (arr != null && arr.isArray() && !arr.isEmpty()) {
                    String norm = q.toLowerCase(java.util.Locale.ROOT);
                    String wantedRoad = null, wantedNumber = null;
                    var mRoad = java.util.regex.Pattern
                            .compile("(?i)(улица|ул\\.|бульвар|б\\-р|проспект|пр\\.|шоссе|ш\\.|переулок|пер\\.)\\s+([\\p{L} .\\-]+)")
                            .matcher(norm);
                    if (mRoad.find()) wantedRoad = mRoad.group(2).trim();
                    var mNum = java.util.regex.Pattern.compile("(\\d+\\p{L}?)").matcher(norm);
                    while (mNum.find()) wantedNumber = mNum.group(1);

                    // Ранжируем варианты: совпадения по улице/номеру и типу "house"/"building" дают приоритет более точному адресу.
                    // Учитываем housenumber2 и street2 для зданий на углу двух улиц
                    // Здания имеют приоритет над дорогами, так как дороги - это только приблизительные координаты
                    // Результаты из города Пермь имеют приоритет над другими населёнными пунктами
                    com.fasterxml.jackson.databind.JsonNode best = null;
                    int bestScore = -1;
                    String bestClass = "";

                    for (com.fasterxml.jackson.databind.JsonNode it : arr) {
                        var addr = it.get("address");
                        String road = addr != null && addr.has("road") ? addr.get("road").asText().toLowerCase(java.util.Locale.ROOT) : "";
                        String road2 = ""; // street2 для зданий на углу
                        String houseNo = addr != null && addr.has("house_number") ? addr.get("house_number").asText().toLowerCase(java.util.Locale.ROOT) : "";
                        String houseNo2 = ""; // housenumber2

                        // Проверяем, что результат находится в городе Пермь
                        String city = addr != null && addr.has("city") ? addr.get("city").asText().toLowerCase(java.util.Locale.ROOT) : "";
                        String town = addr != null && addr.has("town") ? addr.get("town").asText().toLowerCase(java.util.Locale.ROOT) : "";
                        String village = addr != null && addr.has("village") ? addr.get("village").asText().toLowerCase(java.util.Locale.ROOT) : "";
                        boolean isInPerm = city.contains("перм") || town.contains("перм");
                        // Если это другой населённый пункт (не Пермь) - пропускаем
                        boolean isOtherLocality = !isInPerm && (!village.isEmpty() || (!town.isEmpty() && !town.contains("перм")));

                        // Извлекаем дополнительные теги из extratags если есть
                        if (it.has("extratags")) {
                            var tags = it.get("extratags");
                            if (tags.has("addr:street2")) road2 = tags.get("addr:street2").asText().toLowerCase(java.util.Locale.ROOT);
                            if (tags.has("addr:housenumber2")) houseNo2 = tags.get("addr:housenumber2").asText().toLowerCase(java.util.Locale.ROOT);
                        }

                        String type = it.has("type") ? it.get("type").asText() : "";
                        String osm_class = it.has("class") ? it.get("class").asText() : "";
                        int score = 0;

                        // Результаты из города Пермь имеют огромный приоритет(можем твикнуть либо вообще ограничить)
                        if (isInPerm) score += 200;
                        // Результаты из других населённых пунктов штрафуем
                        if (isOtherLocality) score -= 500;

                        // Здания имеют приоритет над дорогами
                        boolean isBuilding = "building".equals(osm_class) || "house".equals(type) ||
                                           "building".equals(type) || "residential".equals(type) ||
                                           "apartments".equals(type);
                        if (isBuilding) score += 100;

                        // Проверяем совпадение улицы (road или street2)
                        if (wantedRoad != null && !wantedRoad.isBlank()) {
                            if (road.contains(wantedRoad)) score += 10;
                            else if (!road2.isEmpty() && road2.contains(wantedRoad)) score += 10;
                        }

                        // Проверяем совпадение номера дома (housenumber или housenumber2)
                        if (wantedNumber != null && !wantedNumber.isBlank()) {
                            String wantedLower = wantedNumber.toLowerCase(java.util.Locale.ROOT);
                            if (houseNo.contains(wantedLower)) score += 20; // Приоритет основному номеру
                            else if (!houseNo2.isEmpty() && houseNo2.contains(wantedLower)) score += 15; // Вторичный номер
                        }

                        if (score > bestScore || (score == bestScore && isBuilding && !"building".equals(bestClass))) {
                            bestScore = score;
                            best = it;
                            bestClass = osm_class;
                        }
                    }
                    if (best == null) best = arr.get(0);

                    // Сохраняем координаты лучшего кандидата, чтобы повторные запросы не вычисляли ранжирование заново.
                    double lat = best.get("lat").asDouble();
                    double lon = best.get("lon").asDouble();
                    cache.save(new GeocodeCache(q, lat, lon)); // 5) записали в кэш
                    return Optional.of(new Point(lat, lon));
                }
                // Адрес не найден
                return Optional.empty();

            } catch (RestClientException ex) {
                // Временные ошибки (GOAWAY, rate limit и пр.): подождём и повторим
                sleep(attempt * 1000L);
                if (attempt == 3) {
                    throw new IllegalArgumentException(
                            "Сервис геокодинга временно недоступен, попробуйте позже");
                }
            }
        }

        return Optional.empty();
    }

    private static synchronized void throttle() {
        long now = System.currentTimeMillis();
        long delta = now - lastCallMs;
        long wait = 1100 - delta; // чуть больше секунды между вызовами
        if (wait > 0) sleep(wait);
        lastCallMs = System.currentTimeMillis();
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }
}
