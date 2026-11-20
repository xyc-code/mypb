package avicit.pb.partydues;

import java.util.*;

public class DuesForm {
    public String id;
    public long version;
    public String entryId;
    public String partyId;
    public int year;
    public int month;
    public List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
}
