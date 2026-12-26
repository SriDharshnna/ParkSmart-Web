package smartparking.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Collection;
import java.util.ArrayList;

public final class Registry<T> {
    private final Map<String, T> records = new LinkedHashMap<>();
    public void add(String key, T item) { records.put(key, item); }
    public T get(String key) { return records.get(key); }
    public T remove(String key) { return records.remove(key); }
    public boolean contains(String key) { return records.containsKey(key); }
    public Collection<T> values() { return new ArrayList<>(records.values()); }
}
