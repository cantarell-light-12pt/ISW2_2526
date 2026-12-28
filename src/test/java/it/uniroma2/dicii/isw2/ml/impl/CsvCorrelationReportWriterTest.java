package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.LabelCorrelation;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;

/**
 * Checks that the report holds one row per metric under its header, in the order it was handed the
 * metrics, its figures written with a point whatever the locale and left empty when they cannot be told.
 */
public class CsvCorrelationReportWriterTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void testOneRowIsWrittenPerMetric() throws IOException, MlException {
        Path file = folder.getRoot().toPath().resolve("reports").resolve("spearman.csv");
        Locale locale = Locale.getDefault();
        Locale.setDefault(Locale.ITALY);
        try {
            CsvCorrelationReportWriter.write(file, List.of(
                    new LabelCorrelation("LOC", 0.41234567, 4583),
                    new LabelCorrelation("DIT", -0.05, 4583),
                    new LabelCorrelation("IS", Double.NaN, 12)));
        } finally {
            Locale.setDefault(locale);
        }

        assertEquals(List.of(
                "Metric,Rho,Rows",
                "LOC,0.4123,4583",
                "DIT,-0.05,4583",
                "IS,,12"), Files.readAllLines(file, StandardCharsets.UTF_8));
    }

}
