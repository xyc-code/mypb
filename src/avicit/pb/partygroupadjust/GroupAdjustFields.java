package avicit.pb.partygroupadjust;

import avicit.platform6.bpmreform.bpmbusiness.dto.FormSecurity;
import java.util.*;

import static avicit.pb.partygroupadjust.GroupAdjustService.*;

final class GroupAdjustFields {
    private static final String ITEM_PREFIX = ITEMS + "__";
    private static final Map<String, String> MAIN_TAGS = new LinkedHashMap<>();
    private static final List<String> ITEM_FIELDS = Arrays.asList("GROUP_NAME", "LEADER_NAME", "MEMBER_COUNT",
            "LEADER_JOB", "DEPARTMENT_NAME", "PARTY_YEARS", "REASON");

    static {
        MAIN_TAGS.put("party-id", "PARTY_ID");
        MAIN_TAGS.put("meeting-name", "MEETING_ID");
        MAIN_TAGS.put("meeting-date", "MEETING_DATE_TEXT");
        MAIN_TAGS.put("group-action", "GROUP_ACTION");
        MAIN_TAGS.put("leader-action", "LEADER_ACTION");
    }

    final boolean draft;
    private final Map<String, FormSecurity> rules = new LinkedHashMap<>();

    GroupAdjustFields(boolean draft, List<FormSecurity> configured) {
        this.draft = draft;
        for (FormSecurity rule : configured) {
            String tag = text(rule.getTag());
            if (MAIN_TAGS.containsKey(tag) || (tag.startsWith(ITEM_PREFIX)
                    && ITEM_FIELDS.contains(tag.substring(ITEM_PREFIX.length())))) {
                rules.put(tag, rule);
            }
        }
    }

    boolean configured() {
        return !rules.isEmpty();
    }

    boolean editable() {
        return draft || rules.values().stream().anyMatch(this::allowsEdit);
    }

    private boolean allowsEdit(FormSecurity rule) {
        return visible(rule) && Integer.valueOf(1).equals(rule.getOperability());
    }

    private boolean visible(FormSecurity rule) {
        return !Integer.valueOf(0).equals(rule.getAccessibility());
    }

    private boolean allowsEdit(String tag) {
        FormSecurity rule = rules.get(tag);
        return rule == null ? draft && !configured() : allowsEdit(rule);
    }

    Map<String, FormSecurity> getRules() {
        return rules;
    }

    void mergeMain(Map<String, Object> submitted, Map<String, Object> stored) {
        MAIN_TAGS.forEach((tag, field) -> {
            if (!allowsEdit(tag) || !submitted.containsKey(field)) submitted.put(field, stored.get(field));
        });
    }

    void mergeItems(List<Map<String, Object>> submitted, List<Map<String, Object>> stored) {
        Map<String, Map<String, Object>> previous = new HashMap<>();
        stored.forEach(row -> previous.put(text(row.get("ID")), row));
        Set<String> seen = new HashSet<>();
        for (Map<String, Object> row : submitted) {
            String id = text(row.get("ID"));
            Map<String, Object> original = id.isEmpty() ? Collections.emptyMap() : previous.get(id);
            require(original != null && (id.isEmpty() || seen.add(id)), "调整明细已更新，请刷新后重试");
            require(draft || !id.isEmpty(), "审批节点只能修改已有明细");
            for (String field : ITEM_FIELDS) {
                if (!allowsEdit(ITEM_PREFIX + field) || !row.containsKey(field)) row.put(field, original.get(field));
            }
            if (!allowsEdit(ITEM_PREFIX + "GROUP_NAME")) row.put("GROUP_ID", original.get("GROUP_ID"));
            if (!allowsEdit(ITEM_PREFIX + "LEADER_NAME")) {
                row.put("LEADER_ID", original.get("LEADER_ID"));
                row.put("EMPLOYEE_CODE", original.get("EMPLOYEE_CODE"));
            }
        }
        require(draft || seen.size() == stored.size(), "审批节点只能修改已有明细");
    }

    void validateRequired(Map<String, Object> form, List<Map<String, Object>> items) {
        rules.forEach((tag, rule) -> {
            if (!allowsEdit(rule) || !Integer.valueOf(1).equals(rule.getRequired())) return;
            String field = MAIN_TAGS.get(tag);
            if (field != null) {
                require(!text(form.get(field)).isEmpty(), "请填写" + rule.getTagName());
            } else {
                String column = tag.substring(ITEM_PREFIX.length());
                for (int i = 0; i < items.size(); i++) {
                    require(!text(items.get(i).get(column)).isEmpty(), "明细第 " + (i + 1) + " 行：请填写" + rule.getTagName());
                }
            }
        });
    }
}
