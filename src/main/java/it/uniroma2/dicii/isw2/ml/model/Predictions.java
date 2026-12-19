package it.uniroma2.dicii.isw2.ml.model;

import java.util.BitSet;

/**
 * What a model answered about every row of a dataset, beside what the dataset says of each: which rows
 * are buggy, and which the model took for buggy.
 * <p>
 * Kept row by row, rather than as the two counts alone, because the what-if study compares the answers
 * on two datasets holding the same classes: a class the model calls buggy as it is and clean once its
 * smells are zeroed is one a gate could have spared, and only the row tells which class that was. The
 * rows are numbered as the dataset predicted holds them.
 */
public final class Predictions {

    private final int rows;
    private final BitSet actualBuggy;
    private final BitSet predictedBuggy;

    /**
     * @param rows           how many rows were predicted
     * @param actualBuggy    which of them the dataset labels buggy. Copied, so that the caller may go on
     *                       writing into it
     * @param predictedBuggy which of them the model took for buggy. Copied, as the other one is
     */
    public Predictions(int rows, BitSet actualBuggy, BitSet predictedBuggy) {
        if (rows < 0 || actualBuggy.length() > rows || predictedBuggy.length() > rows) {
            throw new IllegalArgumentException("The predictions of " + rows + " rows cannot mark row "
                    + (Math.max(actualBuggy.length(), predictedBuggy.length()) - 1) + " as buggy");
        }
        this.rows = rows;
        this.actualBuggy = (BitSet) actualBuggy.clone();
        this.predictedBuggy = (BitSet) predictedBuggy.clone();
    }

    /**
     * @return how many rows were predicted
     */
    public int rows() {
        return rows;
    }

    /**
     * @return how many of them the dataset labels buggy
     */
    public int actualBuggy() {
        return actualBuggy.cardinality();
    }

    /**
     * @return how many of them the model took for buggy
     */
    public int predictedBuggy() {
        return predictedBuggy.cardinality();
    }

    /**
     * @param row the number of a row, as the dataset predicted holds it
     * @return whether the model took it for buggy
     */
    public boolean isPredictedBuggy(int row) {
        if (row < 0 || row >= rows) {
            throw new IndexOutOfBoundsException("No row " + row + " among the " + rows + " predicted");
        }
        return predictedBuggy.get(row);
    }

}
