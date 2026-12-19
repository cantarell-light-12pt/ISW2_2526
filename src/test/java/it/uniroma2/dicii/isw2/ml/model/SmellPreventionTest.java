package it.uniroma2.dicii.isw2.ml.model;

import it.uniroma2.dicii.isw2.ml.exception.MlException;
import org.junit.Test;

import java.util.BitSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks that the classes a gate spared are counted row by row, apart from those it turned buggy, and
 * that their shares are taken of the right populations.
 */
public class SmellPreventionTest {

    private static final int ROWS = 8;

    /**
     * Rows 0 to 4 hold a smell, 5 to 7 none. The model calls 0, 1, 2 and 5 buggy as they are.
     */
    private static final Predictions A = predictions(ROWS, 0, 1, 2, 5);

    /**
     * B+, rows 0 to 4 of A, answered as A's are.
     */
    private static final Predictions WITH_SMELLS = predictions(5, 0, 1, 2);

    /**
     * With the smells zeroed the model calls 0 clean and 3 buggy: one class spared, one turned buggy.
     * Row 5 holds no smell, so it is answered as it was.
     */
    private static final Predictions GATED = predictions(ROWS, 1, 2, 3, 5);

    @Test
    public void testTheClassesSparedAreCountedRowByRow() throws MlException {
        SmellPrevention prevention = SmellPrevention.of(SmellGate.HIGH, A, WITH_SMELLS, GATED);

        assertEquals(SmellGate.HIGH, prevention.gate());
        assertEquals(4, prevention.predictedBuggy());
        assertEquals(3, prevention.preventable());
        assertEquals(4, prevention.gatedPredictedBuggy());
        assertEquals("The difference of the totals would net the class turned buggy against the one spared",
                1, prevention.prevented());
        assertEquals(1, prevention.introduced());
    }

    @Test
    public void testTheSharesAreTakenOfThePredictedAndOfThePreventable() throws MlException {
        SmellPrevention prevention = SmellPrevention.of(SmellGate.HIGH, A, WITH_SMELLS, GATED);

        assertEquals(1.0 / 4, prevention.preventedShare(), 0);
        assertEquals(1.0 / 3, prevention.preventableShare(), 0);
    }

    @Test
    public void testAShareOfNothingIsNoNumber() throws MlException {
        Predictions clean = predictions(ROWS);
        SmellPrevention prevention = SmellPrevention.of(SmellGate.INFO, clean, predictions(5), clean);

        assertEquals(0, prevention.prevented());
        assertTrue(Double.isNaN(prevention.preventedShare()));
        assertTrue(Double.isNaN(prevention.preventableShare()));
    }

    @Test
    public void testDatasetsOfDifferentSizesAreRefused() {
        Predictions shorter = predictions(ROWS - 1, 1);
        assertThrows(MlException.class, () -> SmellPrevention.of(SmellGate.BLOCKER, A, WITH_SMELLS, shorter));
    }

    /**
     * @param rows  how many rows were predicted
     * @param buggy which of them the model took for buggy
     * @return the predictions, every row labelled clean, since only the answers are compared
     */
    private static Predictions predictions(int rows, int... buggy) {
        BitSet predicted = new BitSet(rows);
        for (int row : buggy) {
            predicted.set(row);
        }
        return new Predictions(rows, new BitSet(), predicted);
    }

}
