package it.uniroma2.dicii.isw2.ml.model;

import it.uniroma2.dicii.isw2.ml.exception.MlException;

/**
 * How many of the classes the model takes for buggy a quality gate could have spared: those it calls
 * buggy as they are (dataset A) and clean once the smells the gate covers are zeroed (dataset B_G).
 * <p>
 * The count is of the model's answers on both sides, never of the labels: the label of a class as it
 * would read with no smell was never observed, so the only thing the two datasets can be compared on is
 * what the model makes of each. The rows are paired one by one, since B_G holds A's classes in A's
 * order, rather than the two totals subtracted: a gate may also turn a class the model called clean into
 * one it calls buggy, which the difference of the totals would silently net against the classes spared,
 * and which is therefore reported on its own.
 * <p>
 * The share of the spared classes is reported over two populations, which answer different questions:
 * <ul>
 *     <li>over every class the model takes for buggy in A: how much of the defectiveness it sees in the
 *     project the gate would have removed;</li>
 *     <li>over the preventable ones, i.e. those it takes for buggy among the classes holding a smell
 *     (dataset B+): how much of what a gate could ever have spared it did spare, since zeroing the smells
 *     of a class with none changes nothing about it.</li>
 * </ul>
 *
 * @param gate                which smells were zeroed
 * @param predictedBuggy      how many classes of A the model takes for buggy
 * @param preventable         how many classes of B+ it takes for buggy, i.e. how many of those could have
 *                            been spared by a gate at all
 * @param gatedPredictedBuggy how many classes of B_G it takes for buggy
 * @param prevented           how many classes it takes for buggy in A and for clean in B_G
 * @param introduced          how many classes it takes for clean in A and for buggy in B_G
 */
public record SmellPrevention(SmellGate gate, int predictedBuggy, int preventable, int gatedPredictedBuggy,
                              int prevented, int introduced) {

    /**
     * Compares the answers of a model on a dataset and on the same dataset passed through a gate.
     *
     * @param gate       the gate the second dataset was passed through
     * @param a          the answers on A
     * @param withSmells the answers on B+, the classes of A holding a smell
     * @param gated      the answers on B_G, A's classes in A's order, the smells of the gate zeroed
     * @return how many of the classes the model takes for buggy the gate spared
     * @throws MlException if B_G does not hold as many classes as A, so that they cannot be paired
     */
    public static SmellPrevention of(SmellGate gate, Predictions a, Predictions withSmells, Predictions gated)
            throws MlException {
        if (a.rows() != gated.rows()) {
            throw new MlException("Dataset B_" + gate.getLabel() + " holds " + gated.rows() + " classes "
                    + "where A, which it was built out of, holds " + a.rows() + ": they cannot be paired");
        }
        int prevented = 0;
        int introduced = 0;
        for (int row = 0; row < a.rows(); row++) {
            boolean before = a.isPredictedBuggy(row);
            boolean after = gated.isPredictedBuggy(row);
            if (before && !after) {
                prevented++;
            } else if (!before && after) {
                introduced++;
            }
        }
        return new SmellPrevention(gate, a.predictedBuggy(), withSmells.predictedBuggy(), gated.predictedBuggy(),
                prevented, introduced);
    }

    /**
     * @return the classes spared, over every class of A the model takes for buggy; not a number if it
     * takes none for buggy
     */
    public double preventedShare() {
        return share(prevented, predictedBuggy);
    }

    /**
     * @return the classes spared, over the classes holding a smell the model takes for buggy; not a
     * number if it takes none of them for buggy
     */
    public double preventableShare() {
        return share(prevented, preventable);
    }

    /**
     * @param part  how many classes out of the whole
     * @param whole how many classes there are
     * @return the share, or not a number if there is nothing to take a share of
     */
    private static double share(int part, int whole) {
        return whole == 0 ? Double.NaN : (double) part / whole;
    }

}
