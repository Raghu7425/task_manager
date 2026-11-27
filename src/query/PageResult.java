package query;

import model.Task;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One page of tasks plus paging metadata. */
public class PageResult {
    private final List<Task> items;
    private final int page;
    private final int size;
    private final int totalItems;

    public PageResult(List<Task> items, int page, int size, int totalItems) {
        this.items = List.copyOf(items);
        this.page = page;
        this.size = size;
        this.totalItems = totalItems;
    }

    public List<Task> getItems() { return items; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public int getTotalItems() { return totalItems; }
    public int getTotalPages() { return (totalItems + size - 1) / size; }

    public Map<String, Object> toMap() {
        List<Object> list = new ArrayList<>();
        for (Task t : items) list.add(t.toMap());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("items", list);
        m.put("page", page);
        m.put("size", size);
        m.put("totalItems", totalItems);
        m.put("totalPages", getTotalPages());
        return m;
    }
}
