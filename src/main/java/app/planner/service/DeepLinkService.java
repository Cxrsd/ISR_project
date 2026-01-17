package app.planner.service;

import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class DeepLinkService {

    public String googleUrl(Point origin, List<Point> orderedStops) {
        var sb = new StringBuilder("https://www.google.com/maps/dir/?api=1");
        if (origin != null)
            sb.append("&origin=").append(origin.lat()).append(",").append(origin.lng());
        var dest = orderedStops.get(orderedStops.size()-1);
        sb.append("&destination=").append(dest.lat()).append(",").append(dest.lng());
        if (orderedStops.size() > 1) {
            sb.append("&waypoints=");
            for (int i=0; i<orderedStops.size()-1; i++) {
                var p = orderedStops.get(i);
                if (i>0) sb.append("|");
                sb.append(p.lat()).append(",").append(p.lng());
            }
        }
        sb.append("&travelmode=walking");
        return sb.toString();
    }

    public String yandexUrl(Point origin, List<Point> orderedStops) {
        var pts = new ArrayList<Point>();
        if (origin != null) {
            // При наличии стартовой точки явно добавляем её, иначе маршрут начнётся с первого адреса.
            pts.add(origin);
        }
        pts.addAll(orderedStops);
        return buildYandexUrl(pts);
    }

    private String buildYandexUrl(List<Point> pts) {
        // lat,lon (а не lon,lat). rtt=mt -> pedestrian (явно указываем что маршрут пешеходный(можно убрать авто вроде машина)).
        var sb = new StringBuilder("https://yandex.ru/maps/?rtt=mt&rtext=");
        for (int i = 0; i < pts.size(); i++) {
            var p = pts.get(i);
            if (i > 0) sb.append('~');
            sb.append(String.format(java.util.Locale.US, "%.6f,%.6f", p.lat(), p.lng()));
        }
        return sb.toString();
    }
}