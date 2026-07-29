package com.jhabindra.research.analysis;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class CsvParserTest {
    @Test
    void parsesQuotedFieldsAndEscapedQuotes() {
        CsvTable table = CsvTable.parse("a,b,c\n1,\"two, too\",\"quoted \"\"value\"\"\"\n", "memory.csv");

        assertEquals(1, table.rows().size());
        assertEquals("two, too", table.rows().get(0).get("b"));
        assertEquals("quoted \"value\"", table.rows().get(0).get("c"));
    }

    @Test
    void failsOnUnclosedQuotedField() {
        assertThrows(DataValidationException.class,
                () -> CsvTable.parse("a,b\n1,\"broken\n", "broken.csv"));
    }
}
