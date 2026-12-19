package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.SmellGate;
import it.uniroma2.dicii.isw2.ml.model.SmellPrevention;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * Checks that the report holds one row per gate under its header, its shares written with a point
 * whatever the locale and left empty when there was nothing to take them of.
 */
public class CsvWhatIfReportWriterTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void testOneRowIsWrittenPerGate() throws IOException, MlException {
        Path file = folder.getRoot().toPath().resolve("reports").resolve("whatif.csv");

        CsvWhatIfReportWriter.write(file, List.of(
                new SmellPrevention(SmellGate.HIGH, 4, 3, 4, 1, 1),
                new SmellPrevention(SmellGate.INFO, 0, 0, 0, 0, 0)));

        assertEquals(List.of(
                "Gate,ZeroedSmells,PredictedBuggyA,PreventableBuggyBplus,PredictedBuggyGated,Prevented,"
                        + "Introduced,PreventedShare,PreventableShare",
                "HS,BS HS,4,3,4,1,1,0.25,0.3333",
                "IS,BS HS MS LS IS,0,0,0,0,0,,"), Files.readAllLines(file, StandardCharsets.UTF_8));
    }

}
