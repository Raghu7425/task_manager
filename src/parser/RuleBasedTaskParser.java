package parser;

import model.ParsedTask;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline TaskParser that uses plain String methods. Understands "today", "tomorrow",
 * "next <weekday>", "on the 1st/2nd/15th", and "every day/week/month/year".
 */
public class RuleBasedTaskParser implements TaskParser {
    private static final Pattern ORDINAL = Pattern.compile("\\b(?:on\\s+)?(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)\\b");

    @Override
    public ParsedTask parse(String text, String today) {
        String original = text == null ? "" : text.trim();
        String lower = original.toLowerCase(Locale.ROOT);
        LocalDate base = LocalDate.parse(today);

        String recurrence = null;
        if (lower.contains("every day") || lower.contains("daily")) recurrence = "DAILY";
        else if (lower.contains("every week") || lower.contains("weekly")) recurrence = "WEEKLY";
        else if (lower.contains("every month") || lower.contains("monthly")) recurrence = "MONTHLY";
        else if (lower.contains("every year") || lower.contains("yearly")) recurrence = "YEARLY";

        LocalDate due = null;
        if (lower.contains("tomorrow")) {
            due = base.plusDays(1);
        } else if (lower.contains("today")) {
            due = base;
        } else {
            for (DayOfWeek day : DayOfWeek.values()) {
                String name = day.name().toLowerCase(Locale.ROOT);
                if (lower.contains("next " + name) || lower.contains("on " + name)) {
                    due = base.plusDays(1);
                    while (due.getDayOfWeek() != day) due = due.plusDays(1);
                    break;
                }
            }
        }
        Matcher m = ORDINAL.matcher(lower);
        if (due == null && m.find()) {
            int day = Integer.parseInt(m.group(1));
            due = nextDayOfMonth(base, day);
        }

        String title = cleanTitle(original);
        return new ParsedTask(title, original, due == null ? null : due.toString(), recurrence);
    }

    /** Next date (today or later) that falls on the given day of the month. */
    private static LocalDate nextDayOfMonth(LocalDate base, int day) {
        LocalDate month = base.withDayOfMonth(1);
        for (int i = 0; i < 24; i++) {
            LocalDate candidateMonth = month.plusMonths(i);
            if (day >= 1 && day <= candidateMonth.lengthOfMonth()) {
                LocalDate candidate = candidateMonth.withDayOfMonth(day);
                if (!candidate.isBefore(base)) return candidate;
            }
        }
        return null;
    }

    private static String cleanTitle(String text) {
        String t = text.replaceAll("(?i)^(please\\s+)?(remind me to|remember to|i need to|i have to)\\s+", "");
        t = t.replaceAll("(?i)\\b(every|each)\\s+(day|week|month|year)\\b", "");
        t = t.replaceAll("(?i)\\b(today|tomorrow|daily|weekly|monthly|yearly)\\b", "");
        t = t.replaceAll("(?i)\\b(next|on)\\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b", "");
        t = ORDINAL.matcher(t.toLowerCase(Locale.ROOT)).find()
                ? t.replaceAll("(?i)\\b(?:on\\s+)?(?:the\\s+)?\\d{1,2}(?:st|nd|rd|th)(\\s+of)?\\b", "")
                : t;
        t = t.replaceAll("\\s+", " ").trim();
        t = t.replaceAll("[\\s,.!]+$", "");
        if (t.isEmpty()) return t;
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }
}
