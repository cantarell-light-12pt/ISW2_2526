package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.MlSettings;
import it.uniroma2.dicii.isw2.ml.ModelEvaluator;
import it.uniroma2.dicii.isw2.ml.ModelFactory;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.EvaluationOutcome;
import it.uniroma2.dicii.isw2.ml.model.ModelConfiguration;
import lombok.extern.slf4j.Slf4j;
import weka.classifiers.AbstractClassifier;
import weka.classifiers.Classifier;
import weka.classifiers.Evaluation;
import weka.classifiers.evaluation.NominalPrediction;
import weka.classifiers.evaluation.Prediction;
import weka.core.Instance;
import weka.core.Instances;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Measures a model by cross-validating it over the rows it is given, which are those of the trimmed
 * dataset, as many times as it is configured to, and averaging what it scored.
 * <p>
 * A single cross-validation randomises the rows, stratifies them so that every fold holds the buggy
 * share of the whole, and then trains on nine tenths and tests on the tenth, accumulating the
 * predictions of all ten into a single confusion matrix. Which rows end up sharing a fold is down to
 * that shuffle, and moves a figure by as much as two models differ; so the whole validation is run
 * again over a fresh copy of the rows, each run drawing its shuffle from the seed plus the number of the
 * run, and every figure reported is the mean of the runs. The first run draws from the seed itself, so
 * its folds are those a single run would cut.
 * <p>
 * Balancing happens inside every fold and of its training part alone, without anything here asking for
 * it: the model the factory builds balances whatever it is trained on, and each fold trains a copy of it
 * on its nine tenths. The tenth it is measured on is the rows as they are, as a test set has to be.
 * The feature selection is placed the same way and for the same reason: each fold chooses the
 * attributes out of its nine tenths, so the ten folds may well keep ten different subsets, and none of
 * them was chosen with the tenth it is measured on in hand.
 * <p>
 * The folds are cut here rather than by {@code Evaluation.crossValidateModel}, and cut exactly as it cuts
 * them: the same copy of the rows, the same shuffle and stratification, the same draws from the same
 * {@code Random}, the same copy of the model per fold and the same {@code evaluateModel} on its tenth, so
 * every figure Weka computes for a run comes out to the last digit as it would. What that buys is knowing
 * <i>which</i> row each prediction was of: Weka records them fold after fold in the order of the tenth
 * held out, and this pairs each with the size of its class, which is what NPofB20 is read off. Its
 * ranking is pooled over the ten tenths of a run, as Weka pools the predictions an AUC is read off: every
 * row is ranked by the one model that never saw it.
 */
@Slf4j
public class CrossValidatingEvaluator implements ModelEvaluator {

    /**
     * Which share of the total size a reviewer is taken to afford to inspect, the 20 NPofB20 is named
     * after — fixed rather than configured for that reason.
     */
    private static final double NPOFB_EFFORT_SHARE = 0.20;

    private final ModelFactory factory;
    private final MlSettings settings;

    public CrossValidatingEvaluator(ModelFactory factory, MlSettings settings) {
        this.factory = factory;
        this.settings = settings;
    }

    @Override
    public EvaluationOutcome evaluate(Instances data, ModelConfiguration configuration)
            throws MlException {
        int folds = settings.folds();
        int repetitions = settings.repetitions();
        int positiveClassIndex = EvaluationOutcomes.positiveClassIndex(data, settings.positiveClass());
        int sizeIndex = sizedRowsIndex(data);
        Instant start = Instant.now();
        log.info("Validating {} {} times over {} folds of {} rows", configuration.describe(), repetitions,
                folds, data.numInstances());
        List<EvaluationOutcome> runs = new ArrayList<>(repetitions);
        for (int run = 0; run < repetitions; run++) {
            runs.add(validateOnce(data, configuration, run, positiveClassIndex, sizeIndex));
        }
        EvaluationOutcome outcome = EvaluationOutcomes.mean(runs, Duration.between(start, Instant.now()));
        log.info("{} validated at a mean accuracy {}, AUC {} and NPofB20 {} on the buggy class in {}s",
                configuration.describe(), EvaluationOutcomes.rounded(outcome.accuracy()),
                EvaluationOutcomes.rounded(outcome.areaUnderRoc()),
                EvaluationOutcomes.rounded(outcome.npofb20()), outcome.elapsed().toSeconds());
        return outcome;
    }

    /**
     * Runs one cross-validation, over its own copy of the rows: each run shuffles what it is given, and
     * has to start from the order the caller holds them in, as {@code crossValidateModel} does.
     *
     * @param data               the rows to validate over, which are left as they are
     * @param configuration      which model to train, how to balance the training part of each fold and
     *                           which of its attributes to keep
     * @param run                which run this is, the first being 0: its shuffle is drawn from the seed
     *                           plus this
     * @param positiveClassIndex which value of the label is the buggy class
     * @param sizeIndex          which attribute the size of a class is read off
     * @return what the model scored in this run
     * @throws MlException if the model cannot be trained or tested
     */
    private EvaluationOutcome validateOnce(Instances data, ModelConfiguration configuration, int run,
                                           int positiveClassIndex, int sizeIndex) throws MlException {
        Instances working = new Instances(data);
        List<RankedRow> heldOut = new ArrayList<>(working.numInstances());
        Ranking ranking = new Ranking(positiveClassIndex, sizeIndex, heldOut);
        Evaluation evaluation = crossValidate(working, configuration, new Random((long) settings.seed() + run),
                ranking);
        double npofb20 = EffortAwareRanking.buggyShareFound(heldOut, NPOFB_EFFORT_SHARE);
        EvaluationOutcome outcome = EvaluationOutcomes.from(evaluation, configuration, settings.folds(),
                positiveClassIndex, npofb20);
        log.debug("Run {} of {} scored accuracy {}, AUC {} and NPofB20 {} on the buggy class", run + 1,
                configuration.describe(), EvaluationOutcomes.rounded(outcome.accuracy()),
                EvaluationOutcomes.rounded(outcome.areaUnderRoc()), EvaluationOutcomes.rounded(npofb20));
        return outcome;
    }

    /**
     * Resolves the attribute the size of a class is read off, and checks every row has one: a class of
     * unknown size cannot be placed in a ranking by density, nor charged to the budget of an inspection.
     *
     * @param data the rows to validate over
     * @return the index of the size attribute
     * @throws MlException if there is no such attribute, or a row leaves it blank
     */
    private int sizedRowsIndex(Instances data) throws MlException {
        int sizeIndex = EvaluationOutcomes.sizeIndex(data, settings.sizeAttribute());
        for (Instance row : data) {
            if (row.isMissing(sizeIndex)) {
                throw new MlException("A row leaves '" + settings.sizeAttribute() + "' blank, so it cannot "
                        + "be ranked by bug density for NPofB20");
            }
        }
        return sizeIndex;
    }

    /**
     * Runs the validation itself, cutting the folds as {@code Evaluation.crossValidateModel} does.
     *
     * @param working       the rows to validate over, which this shuffles
     * @param configuration which model to train, how to balance the training part of each fold and
     *                      which of its attributes to keep
     * @param random        what the shuffle and the folds are drawn from
     * @param ranking       where each row held out is collected, with what the model answered of it
     * @return the predictions of every fold, accumulated
     * @throws MlException if the model cannot be trained or tested
     */
    private Evaluation crossValidate(Instances working, ModelConfiguration configuration, Random random,
                                     Ranking ranking) throws MlException {
        int folds = settings.folds();
        try {
            Evaluation evaluation = new Evaluation(working);
            Classifier model = factory.build(configuration);
            working.randomize(random);
            working.stratify(folds);
            for (int fold = 0; fold < folds; fold++) {
                Instances train = working.trainCV(folds, fold, random);
                evaluation.setPriors(train);
                Classifier copy = AbstractClassifier.makeCopy(model);
                copy.buildClassifier(train);
                Instances test = working.testCV(folds, fold);
                int recorded = recordedPredictions(evaluation);
                evaluation.evaluateModel(copy, test);
                ranking.collect(evaluation.predictions(), recorded, test);
            }
            return evaluation;
        } catch (Exception e) {
            // Weka reports everything from an unbuildable classifier to a fold holding a single class
            // as a bare Exception, which leaves nothing more specific to catch
            throw new MlException("Unable to validate " + configuration.describe() + " over " + folds
                    + " folds", e);
        }
    }

    /**
     * @param evaluation the predictions accumulated so far
     * @return how many there are, none before the first fold has been tested
     */
    private static int recordedPredictions(Evaluation evaluation) {
        List<Prediction> predictions = evaluation.predictions();
        return predictions == null ? 0 : predictions.size();
    }

    /**
     * Collects, fold after fold, every row held out with the probability the model trained without it
     * gave the buggy class, its size and whether it was buggy.
     *
     * @param positiveClassIndex which value of the label is the buggy class
     * @param sizeIndex          which attribute the size of a class is read off
     * @param rows               where the rows are collected
     */
    private record Ranking(int positiveClassIndex, int sizeIndex, List<RankedRow> rows) {

        /**
         * @param predictions every prediction recorded so far, those of the fold just tested last
         * @param from        how many had been recorded before it was
         * @param test        the tenth it held out, in the order its predictions were recorded
         * @throws IllegalStateException if the fold recorded a prediction for other than each of its rows,
         *                               which would pair the rows with the answers about others, or
         *                               one without a distribution to rank them by
         */
        void collect(List<Prediction> predictions, int from, Instances test) {
            int recorded = predictions == null ? 0 : predictions.size() - from;
            if (recorded != test.numInstances()) {
                throw new IllegalStateException("A fold of " + test.numInstances() + " rows recorded "
                        + recorded + " predictions, so they cannot be paired with the rows they are of");
            }
            for (int i = 0; i < recorded; i++) {
                if (!(predictions.get(from + i) instanceof NominalPrediction prediction)) {
                    throw new IllegalStateException("A prediction of a nominal label carries no "
                            + "distribution over its values to rank the rows by");
                }
                Instance row = test.instance(i);
                rows.add(new RankedRow(prediction.distribution()[positiveClassIndex], row.value(sizeIndex),
                        (int) row.classValue() == positiveClassIndex));
            }
        }

    }

}
