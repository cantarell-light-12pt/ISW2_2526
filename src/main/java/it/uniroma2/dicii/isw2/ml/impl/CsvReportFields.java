package it.uniroma2.dicii.isw2.ml.impl;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.StringJoiner;

/**
 * How the reports written whole, one comma-separated row per thing they describe, lay out their rows and
 * their numbers, and how they are written.
 * <p>
 * A number goes through {@link BigDecimal} rather than {@code String.format}, which would write the
 * decimal separator of the default locale and split each row in two on a machine whose separator is a
 * comma.
 */
final class CsvReportFields {

    private static final String SEPARATOR = ",";
    private static final String RECORD_SEPARATOR = "\n";

    /**
     * How many decimals a number is written with: a class of the four thousand is a share of .0002.
     */
    private static final int SCALE = 4;

    private CsvReportFields() {
        // Formats fields, and holds none
    }

    /**
     * Writes a report, along with the directory meant to hold it, overwriting anything already at that
     * path: a report is the product of one run.
     *
     * @param file   where to write it
     * @param report its rows, header included
     * @throws IOException if it cannot be written
     */
    static void write(Path file, CharSequence report) throws IOException {
        Path directory = file.getParent();
        if (directory != null) {
            Files.createDirectories(directory);
        }
        Files.writeString(file, report, StandardCharsets.UTF_8);
    }

    /**
     * @param fields the fields of a row, none of which holds a separator
     * @return the row, terminated
     */
    static String line(List<String> fields) {
        StringJoiner joiner = new StringJoiner(SEPARATOR, "", RECORD_SEPARATOR);
        fields.forEach(joiner::add);
        return joiner.toString();
    }

    /**
     * @param value a number
     * @return how it reads in a report, empty if it is not a finite number — which is what a figure comes
     * to when there was nothing to take it of
     */
    static String number(double value) {
        if (!Double.isFinite(value)) {
            return "";
        }
        return BigDecimal.valueOf(value)
                .setScale(SCALE, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

}
