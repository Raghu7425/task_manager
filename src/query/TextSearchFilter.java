package query;

import model.Task;

import java.util.Locale;

/** Case-insensitive search in title and description. */
public class TextSearchFilter implements TaskFilter {
    private final String needle;

    public TextSearchFilter(String text) { this.needle = text.toLowerCase(Locale.ROOT); }

    @Override
    public boolean matches(Task task) {
        return task.getTitle().toLowerCase(Locale.ROOT).contains(needle)
                || task.getDescription().toLowerCase(Locale.ROOT).contains(needle);
    }
}
