package query;

import java.util.ArrayList;
import java.util.List;

/** Filters, sort and page for listTasks. Every field is optional, so it is built with a Builder. */
public final class TaskQuery {
    private final List<TaskFilter> filters;
    private final SortStrategy sort;
    private final int page;
    private final int size;

    private TaskQuery(Builder b) {
        this.filters = List.copyOf(b.filters);
        this.sort = b.sort;
        this.page = b.page;
        this.size = b.size;
    }

    public static Builder builder() { return new Builder(); }

    public List<TaskFilter> getFilters() { return filters; }
    public SortStrategy getSort() { return sort; }
    public int getPage() { return page; }
    public int getSize() { return size; }

    public static final class Builder {
        private final List<TaskFilter> filters = new ArrayList<>();
        private SortStrategy sort = new SortById();
        private int page = 1;
        private int size = 10;

        public Builder filter(TaskFilter filter) { filters.add(filter); return this; }
        public Builder sort(SortStrategy sort) { this.sort = sort; return this; }
        /** 1-based page number. */
        public Builder page(int page) { this.page = page; return this; }
        public Builder size(int size) { this.size = size; return this; }

        public TaskQuery build() { return new TaskQuery(this); }
    }
}
