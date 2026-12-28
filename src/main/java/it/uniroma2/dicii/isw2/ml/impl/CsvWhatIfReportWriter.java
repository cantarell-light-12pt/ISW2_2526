package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.metrics.Metric;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.SmellPrevention;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Writes how many of the classes the what-if model takes for buggy each quality gate could have spared,
 * as a comma-separated file holding one row per gate.
 * <p>
 * Written whole rather than a row at a time, as the evaluation report is: predicting every dataset takes
 * seconds, so there is nothing a later failure could cost that is worth keeping.
 * <p>
 * Its rows and numbers are laid out as {@link CsvReportFields} lays them out.
 */
@Slf4j
public final class CsvWhatIfReportWriter {

    /**
     * How the smells a gate zeroes are listed within their single field.
     */
    private static final String SMELL_SEPARATOR = " ";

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
        StringBuilder report = new StringBuilder(CsvReportFields.line(COLUMNS));
        preventions.forEach(prevention -> report.append(CsvReportFields.line(row(prevention))));
        try {
            CsvReportFields.write(file, report);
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
                CsvReportFields.number(prevention.preventedShare()),
                CsvReportFields.number(prevention.preventableShare()));
    }

}
