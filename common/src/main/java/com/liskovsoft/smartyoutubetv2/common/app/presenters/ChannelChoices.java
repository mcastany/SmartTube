package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Stable channel keys for both the section filter and folder editor. */
public final class ChannelChoices {
    private final Map<String,String> names = new HashMap<>();

    public void add(String key,String name) {
        if (key == null || key.isEmpty()) return;
        if (name != null && !name.trim().isEmpty()) names.put(key,name.trim());
        else if (!names.containsKey(key)) names.put(key,key);
    }

    public String name(String key) { return names.get(key); }

    public List<String> sortedKeys() {
        List<String> ids = new ArrayList<>(names.keySet());
        java.util.Collections.sort(ids,(a,b) -> {
            int order = names.get(a).compareToIgnoreCase(names.get(b));
            return order == 0 ? a.compareTo(b) : order;
        });
        return ids;
    }

    public String[] labels(List<String> keys) {
        Map<String,Integer> counts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : names.values()) {
            Integer count = counts.get(name);
            counts.put(name,count == null ? 1 : count+1);
        }
        String[] result = new String[keys.size()];
        for (int i=0;i<keys.size();i++) {
            String id = keys.get(i);
            String name = names.get(id);
            result[i] = counts.get(name) > 1 && !name.equals(id) ? name+" · "+id : name;
        }
        return result;
    }
}
