package app.planner.service;

import java.util.Locale;
import java.util.regex.Pattern;

public class AddressNormalizer {
    // латинская a -> кириллица а в номере дома (99a -> 99а)
    private static final Pattern LATIN_A = Pattern.compile("(?i)(\\d+)\\s*a(\\b|$)");
    private static final Pattern GAGARINA_WORD = Pattern.compile("(?i)\\bгагарина\\b");

    // Маппинг угловых зданий: некоторые здания имеют два адреса, но в OSM записан только один
    // Формат: "улица номер" -> "правильная улица номер"
    private static final java.util.Map<String, String> CORNER_BUILDINGS = java.util.Map.of(
            "лебедева 47", "крупской 29",
            "лебедева 48", "крупской 27"
    );

    // есть ли в строке тип улицы
    private static final String[] STREET_TYPES = {
            "ул.", "улица", "бульвар","б.","бр.", "б-р", "проспект", "пр.", "переулок", "пер.", "шоссе", "ш."
    };

    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.trim();

        // заменить латинскую 'a' после числа на кириллицу 'а'
        s = LATIN_A.matcher(s).replaceAll("$1а$2");

        // убрать заведомо лишнее (подъезд/кв/под.)
        s = s.replaceAll("(?i)\\b(подъезд|под\\.|кв\\.|квартира|п\\d+)\\b.*", "").trim();

        // Проверяем, есть ли этот адрес в маппинге угловых зданий (до добавления типа улицы)
        String normalized = checkCornerBuilding(s);
        if (normalized != null) s = normalized;

        // Добавляем тип улицы только для известных случаев (например, бульвар Гагарина)
        // Для остальных НЕ добавляем "ул." - Nominatim лучше ищет без него
        if (!containsStreetType(s)) {
            String preferred = preferMissingType(s);
            if (preferred != null) s = preferred;
            // Иначе оставляем как есть - Nominatim найдёт по "Пермь, Гагарина 18"
        }

        // подклеим город в начале
        if (!s.toLowerCase(Locale.ROOT).startsWith("перм"))
            s = "Пермь, " + s;

        return s;
    }

    /**
     * Проверяет, является ли адрес угловым зданием с известным маппингом.
     * Возвращает правильный адрес или null, если маппинг не найден.
     */
    private static String checkCornerBuilding(String address) {
        String low = address.toLowerCase(Locale.ROOT).trim();
        // Убираем префиксы типа "ул.", "улица" для сравнения
        for (String type : STREET_TYPES) {
            low = low.replaceFirst("(?i)^" + Pattern.quote(type) + "\\s*", "");
        }
        low = low.trim();

        // Проверяем точное совпадение или с добавлением города
        for (var entry : CORNER_BUILDINGS.entrySet()) {
            String pattern = entry.getKey();
            if (low.equals(pattern) || low.startsWith(pattern + " ") ||
                low.matches("(?i)перм[ьи],?\\s+" + Pattern.quote(pattern) + ".*")) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static boolean containsStreetType(String s) {
        String low = s.toLowerCase(Locale.ROOT);
        for (String t : STREET_TYPES) if (low.contains(t)) return true;
        return false;
    }

    private static String preferMissingType(String s) {
        if (GAGARINA_WORD.matcher(s).find()) return formatGagarinaBoulevard(s);
        return null;
    }

    private static String formatGagarinaBoulevard(String s) {
        var matcher = GAGARINA_WORD.matcher(s);
        if (!matcher.find()) return null;
        var before = s.substring(0, matcher.start()).strip();
        var after = s.substring(matcher.end()).strip();
        var sb = new StringBuilder("бульвар Гагарина");
        // Финишируем сборку так, чтобы номер дома и прочие хвосты сохранили первоначальный порядок.
        if (!after.isEmpty()) {
            if (!after.startsWith(",")) sb.append(' ');
            sb.append(after);
        }
        if (!before.isEmpty()) {
            if (!before.endsWith(",")) sb.append(' ');
            sb.append(before);
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }
}
