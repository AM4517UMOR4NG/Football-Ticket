package com.example.ticketbooking.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CsvSanitizerEdgeCaseTest {

    @Test
    void neutralizesLeadingTabAndCarriageReturnFormulaTriggers() {
        assertEquals("'\t=cmd|' /C calc'!A0", CsvSanitizer.escapeCell("\t=cmd|' /C calc'!A0"));
        assertEquals("\"'\r=HYPERLINK()\"", CsvSanitizer.escapeCell("\r=HYPERLINK()"));
    }

    @Test
    void escapesMultiQuotesNewlinesAndPreservesUnicode() {
        assertEquals("\"He said \"\"Go\"\"\nLine 2\"", CsvSanitizer.escapeCell("He said \"Go\"\nLine 2"));
        assertEquals("Stadion Gelora Bung Karno", CsvSanitizer.escapeCell("Stadion Gelora Bung Karno"));
        assertEquals("", CsvSanitizer.escapeCell(""));
        assertEquals("", CsvSanitizer.escapeCell(null));
    }
}
