package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.LabelCorrelationAnalyzer;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.LabelCorrelation;
import org.junit.Test;
import weka.core.Attribute;
import weka.core.DenseInstance;
import weka.core.Instances;
import weka.core.Utils;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks the correlations against figures worked out by hand, ties shared out as the mean of the ranks
 * they span, and that the buggy class is read off its value and the rows handed in are left as they were.
 */
public class SpearmanCorrelationAnalyzerTest {

    private static final double DELTA = 1e-9;
    private static final double MISSING = Utils.missingValue();

    private static final List<String> NOT_BUGGY_FIRST = List.of(SyntheticInstances.NOT_BUGGY,
            SyntheticInstances.BUGGY);
    private static final List<String> BUGGY_FIRST = List.of(SyntheticInstances.BUGGY,
            SyntheticInstances.NOT_BUGGY);

    private final LabelCorrelationAnalyzer analyzer =
            new SpearmanCorrelationAnalyzer(SyntheticInstances.BUGGY);

    /**
     * Ranks 1 to 4 against a label ranked 1.5, 1.5, 3.5, 3.5: a covariance of 4 over the square root of
     * 5 times 4.
     */
    @Test
    public void testAMetricGrowingWithTheLabelCorrelatesPositively() throws MlException {
        Instances data = dataset(NOT_BUGGY_FIRST, new double[][]{{1, 2, 3, 4}},
                new boolean[]{false, false, true, true});

        LabelCorrelation correlation = analyzer.correlate(data).getFirst();

        assertEquals("m0", correlation.metric());
        assertEquals(4 / Math.sqrt(20), correlation.rho(), DELTA);
        assertEquals(4, correlation.rows());
    }

    @Test
    public void testAMetricShrinkingWithTheLabelCorrelatesNegatively() throws MlException {
        Instances data = dataset(NOT_BUGGY_FIRST, new double[][]{{4, 3, 2, 1}},
                new boolean[]{false, false, true, true});

        assertEquals(-4 / Math.sqrt(20), analyzer.correlate(data).getFirst().rho(), DELTA);
    }

    /**
     * The two 1s share ranks 1 and 2, so the metric ranks 1.5, 1.5, 3, 4 against a label ranked 1.5, 3.5,
     * 1.5, 3.5: a covariance of 1 over the square root of 4.5 times 4.
     */
    @Test
    public void testTiedValuesShareTheMeanOfTheirRanks() throws MlException {
        Instances data = dataset(NOT_BUGGY_FIRST, new double[][]{{1, 1, 2, 3}},
                new boolean[]{false, true, false, true});

        assertEquals(1 / Math.sqrt(18), analyzer.correlate(data).getFirst().rho(), DELTA);
    }

    @Test
    public void testMidRanks() {
        assertArrayEquals(new double[]{3, 1.5, 4.5, 1.5, 4.5}, SpearmanCorrelationAnalyzer.midRanks(
                new double[]{2, 0, 7, 0, 7}), DELTA);
    }

    @Test
    public void testAConstantMetricCorrelatesWithNothing() throws MlException {
        Instances data = dataset(NOT_BUGGY_FIRST, new double[][]{{5, 5, 5, 5}},
                new boolean[]{false, false, true, true});

        assertTrue(Double.isNaN(analyzer.correlate(data).getFirst().rho()));
    }

    @Test
    public void testALabelOfOneClassCorrelatesWithNothing() throws MlException {
        Instances data = dataset(NOT_BUGGY_FIRST, new double[][]{{1, 2, 3, 4}},
                new boolean[]{true, true, true, true});

        assertTrue(Double.isNaN(analyzer.correlate(data).getFirst().rho()));
    }

    /**
     * The row the metric is not measured in is left out of its correlation, and of nothing else: the rows
     * left are those of the first test, while the second metric is measured over all five.
     */
    @Test
    public void testARowIsLeftOutOfTheMetricsItHoldsNoValueOf() throws MlException {
        Instances data = dataset(NOT_BUGGY_FIRST, new double[][]{{1, MISSING, 3, 4, 5}, {1, 2, 3, 4, 5}},
                new boolean[]{false, true, false, true, true});

        List<LabelCorrelation> correlations = analyzer.correlate(data);

        assertEquals(2, correlations.size());
        assertEquals(4 / Math.sqrt(20), correlations.get(0).rho(), DELTA);
        assertEquals(4, correlations.get(0).rows());
        assertEquals(5, correlations.get(1).rows());
    }

    /**
     * Declaring the buggy value first changes the index the label stores it under, and nothing of the
     * figure, which only holds if the buggy class is read off its value.
     */
    @Test
    public void testTheBuggyClassIsReadOffItsValue() throws MlException {
        double[][] metrics = {{1, 1, 2, 3}};
        boolean[] buggy = {false, true, false, true};

        double notBuggyFirst = analyzer.correlate(dataset(NOT_BUGGY_FIRST, metrics, buggy)).getFirst().rho();
        double buggyFirst = analyzer.correlate(dataset(BUGGY_FIRST, metrics, buggy)).getFirst().rho();

        assertEquals(notBuggyFirst, buggyFirst, DELTA);
        assertTrue(buggyFirst > 0);
    }

    @Test
    public void testTheRowsCorrelatedAreNotWrittenInto() throws MlException {
        Instances data = dataset(NOT_BUGGY_FIRST, new double[][]{{3, 1, 2, 3}},
                new boolean[]{false, true, false, true});
        Instances before = new Instances(data);

        analyzer.correlate(data);

        assertEquals(before.toString(), data.toString());
    }

    @Test
    public void testALabelThatIsNotAClassIsRefused() {
        Instances data = dataset(NOT_BUGGY_FIRST, new double[][]{{1, 2}},
                new boolean[]{false, true});
        data.setClassIndex(0);

        assertThrows(MlException.class, () -> analyzer.correlate(data));
    }

    @Test
    public void testALabelWithNoBuggyValueIsRefused() {
        Instances data = dataset(List.of("no", "yes"), new double[][]{{1, 2}},
                new boolean[]{false, true});

        assertThrows(MlException.class, () -> analyzer.correlate(data));
    }

    /**
     * @param labels  the values of the label, in the order the header declares them; the second of the
     *                two is the one a row marked buggy takes when neither is the buggy value
     * @param metrics the values of each metric, one array per metric, one value per row
     * @param buggy   whether each row is buggy
     * @return the rows, the label last and set as the class
     */
    private static Instances dataset(List<String> labels, double[][] metrics, boolean[] buggy) {
        ArrayList<Attribute> attributes = new ArrayList<>();
        for (int m = 0; m < metrics.length; m++) {
            attributes.add(new Attribute("m" + m));
        }
        attributes.add(new Attribute("Buggy", labels));
        Instances data = new Instances("correlation", attributes, buggy.length);
        data.setClassIndex(metrics.length);
        int buggyValue = labels.contains(SyntheticInstances.BUGGY)
                ? labels.indexOf(SyntheticInstances.BUGGY) : 1;
        for (int row = 0; row < buggy.length; row++) {
            double[] values = new double[metrics.length + 1];
            for (int m = 0; m < metrics.length; m++) {
                values[m] = metrics[m][row];
            }
            values[metrics.length] = buggy[row] ? buggyValue : 1 - buggyValue;
            data.add(new DenseInstance(1, values));
        }
        return data;
    }

}
