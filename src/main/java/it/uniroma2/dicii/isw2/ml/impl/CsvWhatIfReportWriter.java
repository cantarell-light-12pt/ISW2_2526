package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.metrics.Metric;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.SmellPrevention;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.StringJoiner;
import java.util.stream.Collectors;

/**
 * Writes how many of the classes the what-if model takes for buggy each quality gate could have spared,
 * as a comma-separated file holding one row per gate.
 * <p>
 * Written whole rather than a row at a time, as the evaluation report is: predicting every dataset takes
 * seconds, so there is nothing a later failure could cost that is worth keeping.
 * <p>
 * The shares go through {@link BigDecimal} rather than {@code String.format}, which would write the
 * decimal separator of the default locale and split each row in two on a machine whose separator is a
 * comma.
 */
@Slf4j
public final class CsvWhatIfReportWriter {

    private static final String SEPARATOR = ",";
    private static final String RECORD_SEPARATOR = "\n";

    /**
     * How the smells a gate zeroes are listed within their single field.
     */
    private static final String SMELL_SEPARATOR = " ";

    /**
     * How many decimals a share is written with: a class of the four thousand is a share of .0002.
     */
    private static final int SCALE = 4;

    private static final List<String> COLUMNS = List.of("Gate", "ZeroedSmells", "PredictedBuggyA",
            "PreventableBuggyBplus", "PredictedBuggyGated", "Prevented", "Introduced", "PreventedShare",
            "PreventableShare");

    private CsvWhatIfReportWriter() {
        // Writes reports, and holds none
    }

    /**
     * Writes the report, along with the directory meant to hold it, overwriting anything already at that
     * path: a report is the product of one run.
     *
     * @param file        where to write it
     * @param preventions what each gate spared, in the order the rows are to be written
     * @throws MlException if it cannot be written
     */
    public static void write(Path file, List<SmellPrevention> preventions) throws MlException {
        StringBuilder report = new StringBuilder(line(COLUMNS));
        preventions.forEach(prevention -> report.append(line(row(prevention))));
        try {
            Path directory = file.getParent();
            if (directory != null) {
                Files.createDirectories(directory);
            }
            Files.writeString(file, report, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new MlException("Unable to write the what-if report '" + file + "'", e);
        }
        log.info("Wrote what each gate spared to {}", file);
    }

    /**
     * @param prevention what a gate spared
     * @return the fields of its row, in the order of the header
     */
    private static List<String> row(SmellPrevention prevention) {
        return List.of(prevention.gate().getLabel(),
                prevention.gate().zeroedMetrics().stream().map(Metric::name)
                        .collect(Collectors.joining(SMELL_SEPARATOR)),
                String.valueOf(prevention.predictedBuggy()),
                String.valueOf(prevention.preventable()),
                String.valueOf(prevention.gatedPredictedBuggy()),
                String.valueOf(prevention.prevented()),
                String.valueOf(prevention.introduced()),
                format(prevention.preventedShare()),
                format(prevention.preventableShare()));
    }

    /**
     * @param fields the fields of a row, none of which holds a separator
     * @return the row, terminated
     */
    private static String line(List<String> fields) {
        StringJoiner joiner = new StringJoiner(SEPARATOR, "", RECORD_SEPARATOR);
        fields.forEach(joiner::add);
        return joiner.toString();
    }

    /**
     * @param value a share
     * @return how it reads in the report, empty if it is not a finite number — which is what a share
     * comes to when there was nothing to take it of
     */
    private static String format(double value) {
        if (!Double.isFinite(value)) {
            return "";
        }
        return BigDecimal.valueOf(value)
                .setScale(SCALE, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

}
