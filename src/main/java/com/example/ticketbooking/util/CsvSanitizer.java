package com.example.ticketbooking.util;

/**
 * RFC-4180 CSV cell formatter with OWASP spreadsheet formula injection neutralization.
 */
public final class CsvSanitizer {

    private CsvSanitizer() {
    }

    /**
     * Neutralizes leading spreadsheet formula triggers (=, +, -, @, tab, CR) and
     * applies RFC-4180 double-quote escaping when needed.
     */
    public static String escapeCell(Object value) {
        if (value == null) {
            return "";
        }
        String raw = String.valueOf(value);
        String safe = raw;
        if (!safe.isEmpty() && isFormulaTrigger(safe.charAt(0))) {
            safe = "'" + safe;
        }
        boolean needsQuoting = safe.contains(",") || safe.contains("\"")
                || safe.contains("\n") || safe.contains("\r");
        if (needsQuoting) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private static boolean isFormulaTrigger(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r';
    }
}
