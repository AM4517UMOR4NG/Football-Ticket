package com.example.ticketbooking.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CsvSanitizerTest {

    @Test
    void handlesNullAndPlainValues() {
        assertThat(CsvSanitizer.escapeCell(null)).isEmpty();
        assertThat(CsvSanitizer.escapeCell("BK-1001")).isEqualTo("BK-1001");
        assertThat(CsvSanitizer.escapeCell(250000)).isEqualTo("250000");
    }

    @Test
    void quotesCommasQuotesAndNewlinesPerRfc4180() {
        assertThat(CsvSanitizer.escapeCell("Arsenal, London")).isEqualTo("\"Arsenal, London\"");
        assertThat(CsvSanitizer.escapeCell("VIP \"North\"")).isEqualTo("\"VIP \"\"North\"\"\"");
        assertThat(CsvSanitizer.escapeCell("Line1\nLine2")).isEqualTo("\"Line1\nLine2\"");
    }

    @Test
    void neutralizesSpreadsheetFormulaInjectionTriggers() {
        assertThat(CsvSanitizer.escapeCell("=CMD|' /C calc'!A0")).isEqualTo("'=CMD|' /C calc'!A0");
        assertThat(CsvSanitizer.escapeCell("+SUM(A1:A9)")).isEqualTo("'+SUM(A1:A9)");
        assertThat(CsvSanitizer.escapeCell("-2+3")).isEqualTo("'-2+3");
        assertThat(CsvSanitizer.escapeCell("@HYPERLINK(\"http://evil\")"))
                .isEqualTo("\"'@HYPERLINK(\"\"http://evil\"\")\"");
        assertThat(CsvSanitizer.escapeCell("\t=1+1")).isEqualTo("'\t=1+1");
    }
}
