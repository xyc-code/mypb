package avicit.pb.partyscore;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;

final class ScoreRules {
    static final String SELF = "SELF", OFFICE = "OFFICE", BOTH = "BOTH";
    static final Set<String> SELF_CATEGORIES = new HashSet<>(Arrays.asList("EXCHANGE", "HONOR"));
    static final List<String> LEVELS = Arrays.asList("国家级", "省部级", "地市级", "公司级", "基层级");
    static final List<String> ITEM_FIELDS = Arrays.asList("PARTY_ID", "RULE_ID", "AWARD_LEVEL", "POINTS", "EVENT_DATE_TEXT", "ITEM_NOTE");

    static List<String> itemFields(String source) {
        return SELF.equals(source) ? ITEM_FIELDS.subList(1, ITEM_FIELDS.size()) : ITEM_FIELDS;
    }
    static final List<String> ITEM_LABELS = Arrays.asList("基层党组织", "计分依据", "获奖级别", "分值", "事项日期", "积分说明");

    private ScoreRules() {}

    static String text(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    static String id() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    static String limit(Object value, int max, String label) {
        String result = text(value);
        require(result.length() <= max, label + "最多填写" + max + "个字符");
        return result;
    }

    static java.sql.Date eventDate(Object value) {
        String input = text(value);
        if (input.isEmpty()) return null;
        try {
            return java.sql.Date.valueOf(LocalDate.parse(input));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("请填写有效的事项日期");
        }
    }

    static BigDecimal decimal(Object proposed, String label) {
        try {
            BigDecimal value = new BigDecimal(text(proposed));
            require(value.signum() > 0 && value.compareTo(new BigDecimal("100000000")) < 0
                            && value.stripTrailingZeros().scale() <= 6, label + "须为正数，最多保留六位小数");
            return value.stripTrailingZeros();
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("请填写有效的" + label);
        }
    }

    static final int LAST_YEAR = 2035;

    static int currentYear() {
        return LocalDate.now(ZoneId.of("Asia/Shanghai")).getYear();
    }

    static int year(LocalDate date) {
        return date.getYear() + (date.getMonthValue() == 12 ? 1 : 0);
    }

    static String reservation(int year, String party, String rule) {
        return year + ":" + party + ":" + rule;
    }

    static Map<String, Object> ruleOptions(Map<String, Object> rule) {
        Map<String, Object> options = new LinkedHashMap<>();
        String values = text(rule.get("FIXED_OPTIONS"));
        if (values.isEmpty()) {
            options.put("核定分值", null);
        } else {
            for (String value : values.split("\\|")) {
                String[] pair = value.split("=", 2);
                options.put(pair[0], pair.length == 1 ? null : new BigDecimal(pair[1]));
            }
        }
        return options;
    }

    static BigDecimal defaultPoints(Map<String, Object> rule) {
        BigDecimal value = (BigDecimal) rule.get("DEFAULT_POINTS");
        if (value != null) return value;
        return ruleOptions(rule).values().stream().filter(Objects::nonNull).map(BigDecimal.class::cast).findFirst().orElse(null);
    }

    static BigDecimal points(Map<String, Object> rule, String option, Object proposed) {
        Map<String, Object> options = ruleOptions(rule);
        require(options.containsKey(option), "请选择适用的分值档位");
        if (options.get(option) != null) return (BigDecimal) options.get(option);
        BigDecimal value = decimal(proposed, "核定分值");
        BigDecimal min = (BigDecimal) rule.get("MIN_SCORE");
        BigDecimal max = (BigDecimal) rule.get("MAX_SCORE");
        require((min == null || value.compareTo(min) >= 0) && (max == null || value.compareTo(max) <= 0),
                "核定分值超出该指标设置的取分范围");
        return value;
    }

    static List<Map<String, Object>> summary(List<Map<String, Object>> rows) {
        Map<List<Object>, BigDecimal> subtotals = new LinkedHashMap<>();
        Map<List<Object>, BigDecimal> categories = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            if (!countsForYear(row)) continue;
            List<Object> key = Arrays.asList(row.get("SCORE_YEAR"), row.get("PARTY_ID"), row.get("PARTY_NAME"),
                    row.get("CATEGORY"), row.get("PARENT_CAP"), row.get("DEDUCTION"), row.get("GROUP_NAME"), row.get("GROUP_CAP"));
            subtotals.merge(key, (BigDecimal) row.get("POINTS"), BigDecimal::add);
        }
        subtotals.forEach((key, total) -> categories.merge(key.subList(0, 6),
                capped(total, (BigDecimal) key.get(7)), BigDecimal::add));
        Map<List<Object>, Map<String, Object>> totals = new LinkedHashMap<>();
        categories.forEach((key, total) -> {
            Map<String, Object> row = totals.computeIfAbsent(key.subList(0, 3), identity -> {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("SCORE_YEAR", identity.get(0));
                result.put("PARTY_ID", identity.get(1));
                result.put("PARTY_NAME", identity.get(2));
                result.put("ADDED", BigDecimal.ZERO);
                result.put("DEDUCTED", BigDecimal.ZERO);
                return result;
            });
            String column = "1".equals(text(key.get(5))) ? "DEDUCTED" : "ADDED";
            row.put(column, ((BigDecimal) row.get(column)).add(capped(total, (BigDecimal) key.get(4))));
        });
        totals.values().forEach(row -> row.put("NET", ((BigDecimal) row.get("ADDED")).subtract((BigDecimal) row.get("DEDUCTED"))));
        return new ArrayList<>(totals.values());
    }

    static boolean countsForYear(Map<String, Object> row) {
        return "APPROVED".equals(row.get("RESULT_CODE")) && !"1".equals(text(row.get("DUPLICATE_EXCLUDED")));
    }

    private static BigDecimal capped(BigDecimal total, BigDecimal cap) {
        return cap == null ? total : total.min(cap);
    }
}
