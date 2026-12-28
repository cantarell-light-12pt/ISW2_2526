package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.LabelCorrelation;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Writes how strongly each metric moves with the label, as a comma-separated file holding one row per
 * metric, in the order the dataset holds them.
 * <p>
 * Written whole, as the what-if report is: the correlations take moments, so there is nothing a later
 * failure could cost that is worth keeping.
 */
@Slf4j
public final class CsvCorrelationReportWriter {

    private static final List<String> COLUMNS = List.of("Metric", "Rho", "Rows");

    private CsvCorrelationReportWriter() {
        // Writes reports, and holds none
    }

    /**
     * Writes the report, along with the directory meant to hold it, overwriting anything already at that
     * path: a report is the product of one run.
     *
     * @param file         where to write it
     * @param correlations the correlation of each metric, in the order the rows are to be written
     * @throws MlException if it cannot be written
     */
    public static void write(Path file, List<LabelCorrelation> correlations) throws MlException {
        StringBuilder report = new StringBuilder(CsvReportFields.line(COLUMNS));
        correlations.forEach(correlation -> report.append(CsvReportFields.line(List.of(correlation.metric(),
                CsvReportFields.number(correlation.rho()), String.valueOf(correlation.rows())))));
        try {
            CsvReportFields.write(file, report);
        } catch (IOException e) {
            throw new MlException("Unable to write the correlation report '" + file + "'", e);
        }
        log.info("Wrote the correlation of each metric with the label to {}", file);
    }

}
