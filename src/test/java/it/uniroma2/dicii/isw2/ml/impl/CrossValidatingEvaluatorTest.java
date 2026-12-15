package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.MlSettings;
import it.uniroma2.dicii.isw2.ml.ModelEvaluator;
import it.uniroma2.dicii.isw2.ml.ModelFactory;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.BalancingKind;
import it.uniroma2.dicii.isw2.ml.model.ClassifierKind;
import it.uniroma2.dicii.isw2.ml.model.EvaluationOutcome;
import it.uniroma2.dicii.isw2.ml.model.FeatureSelectionKind;
import it.uniroma2.dicii.isw2.ml.model.ModelConfiguration;
import org.junit.Before;
import org.junit.Test;
import weka.classifiers.Evaluation;
import weka.classifiers.rules.ZeroR;
import weka.core.Instances;

import java.util.List;
import java.util.Random;

import static it.uniroma2.dicii.isw2.ml.impl.SyntheticInstances.configuration;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks that a model is really trained and tested over the folds, and that the figures come back off
 * the buggy class.
 */
public class CrossValidatingEvaluatorTest {

    /**
     * The models these tests measure, trained on the rows as they are and on every attribute of them.
     */
    private static final ModelConfiguration IBK = configuration(ClassifierKind.IBK, BalancingKind.NONE);
    private static final ModelConfiguration NAIVE_BAYES =
            configuration(ClassifierKind.NAIVE_BAYES, BalancingKind.NONE);
    private static final ModelConfiguration RANDOM_FOREST =
            configuration(ClassifierKind.RANDOM_FOREST, BalancingKind.NONE);

    private static final int ROWS = 60;

    /**
     * The shape of the real dataset: a fifth of the rows buggy, and nothing to tell them apart.
     */
    private static final int IMBALANCED_ROWS = 100;
    private static final int IMBALANCED_BUGGY_ROWS = 20;

    private static final double TOLERANCE = 1e-9;

    private Instances data;
    private MlSettings settings;
    private ModelEvaluator evaluator;

    @Before
    public void setUp() {
        data = SyntheticInstances.separable(ROWS);
        settings = SyntheticInstances.settings();
        evaluator = new CrossValidatingEvaluator(new WekaClassifierFactory(settings), settings);
    }

    /**
     * The label is readable off one of the attributes, so a model that was actually trained and tested
     * has to find it. A score around chance would mean the folds were being cut or read wrongly.
     */
    @Test
    public void testEveryMeasureIsOfAModelThatFoundTheBuggyRows() throws MlException {
        EvaluationOutcome outcome = evaluator.evaluate(data, NAIVE_BAYES);
        assertTrue("The buggy class went unfound", outcome.areaUnderRoc() > 0.9);
        assertTrue(outcome.accuracy() > 0.9);
        assertTrue(outcome.precision() > 0.9);
        assertTrue(outcome.recall() > 0.9);
        assertTrue(outcome.fMeasure() > 0.9);
        assertTrue("Kappa says the model did no better than guessing", outcome.kappa() > 0.9);
    }

    /**
     * The one case that tells the two classes apart. A model answering "not buggy" to every row scores
     * a recall of 1 on the not-buggy class and of 0 on the buggy one, so a per-class figure read off
     * the wrong index comes back as the opposite of what it should be — and comes back looking
     * excellent, which is how the mistake survives.
     */
    @Test
    public void testThePerClassFiguresAreReadOffTheBuggyClass() throws MlException {
        Instances imbalanced = SyntheticInstances.imbalanced(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS);
        ModelFactory alwaysNotBuggy = configuration -> new ZeroR();
        EvaluationOutcome outcome = new CrossValidatingEvaluator(alwaysNotBuggy, settings)
                .evaluate(imbalanced, NAIVE_BAYES);

        assertEquals("The recall reported is the one of the not-buggy class", 0.0, outcome.recall(), TOLERANCE);
        // F1 of a class nothing was predicted for is 2*0*0/(0+0), which is why the report writes a
        // blank where a model that found nothing would otherwise read as having scored a zero
        assertFalse("F1 of a class nothing was predicted for is no number",
                Double.isFinite(outcome.fMeasure()));
        assertEquals("A model finding nothing still scores the majority share",
                1 - (double) IMBALANCED_BUGGY_ROWS / IMBALANCED_ROWS, outcome.accuracy(), TOLERANCE);
        assertEquals("Kappa is what says that accuracy was worth nothing", 0.0, outcome.kappa(), TOLERANCE);
    }

    /**
     * That every prediction is made on a row the model was not trained on, which is the whole claim a
     * cross-validation makes and the one nothing in this class does by hand — Weka cuts the folds.
     * <p>
     * A single-neighbour classifier is what settles it. Its nearest neighbour to a row it was trained on
     * is that row itself, at distance zero, so it answers with the label it was given and scores exactly
     * 1 on any training set, however unlearnable. These rows are pure noise: an accuracy below 1 can
     * only mean it was asked about rows it had not been shown.
     */
    @Test
    public void testAModelIsOnlyEverTestedOnRowsItWasNotTrainedOn() throws MlException {
        Instances unlearnable = SyntheticInstances.imbalanced(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS);
        MlSettings singleNeighbour = SyntheticInstances.settings(ClassifierKind.IBK, SyntheticInstances.BUGGY);
        EvaluationOutcome outcome =
                new CrossValidatingEvaluator(new WekaClassifierFactory(singleNeighbour), singleNeighbour)
                        .evaluate(unlearnable, IBK);

        assertTrue("Every row was its own nearest neighbour: the model was tested on its training set",
                outcome.accuracy() < 1.0);
        assertTrue("Noise was predicted better than noise can be", outcome.areaUnderRoc() < 0.9);
    }

    @Test
    public void testTheOutcomeNamesTheModelAndTheValidationsItWasMeasuredBy() throws MlException {
        EvaluationOutcome outcome = evaluator.evaluate(data, NAIVE_BAYES);
        assertEquals(ClassifierKind.NAIVE_BAYES, outcome.classifier());
        assertEquals(settings.folds(), outcome.folds());
        assertEquals(settings.repetitions(), outcome.repetitions());
    }

    @Test
    public void testEveryConfiguredModelCanBeMeasured() throws MlException {
        for (ClassifierKind kind : ClassifierKind.values()) {
            EvaluationOutcome outcome = evaluator.evaluate(data, configuration(kind, BalancingKind.NONE));
            assertEquals(kind, outcome.classifier());
            assertTrue("The separable rows defeated " + kind.getLabel(), outcome.accuracy() > 0.9);
        }
    }

    /**
     * Every technique is applied inside the folds, to the part each of them trains on, and has to leave
     * a model able to find what the rows give away — and the outcome has to say which technique it was
     * measured under, since the report tells the runs apart by nothing else.
     */
    @Test
    public void testEveryBalancingTechniqueCanBeMeasured() throws MlException {
        Instances imbalanced = SyntheticInstances.separable(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS);
        for (BalancingKind balancing : BalancingKind.values()) {
            EvaluationOutcome outcome =
                    evaluator.evaluate(imbalanced, configuration(ClassifierKind.NAIVE_BAYES, balancing));
            assertEquals(balancing, outcome.balancing());
            assertTrue("The separable rows defeated a model balanced by " + balancing.getLabel(),
                    outcome.accuracy() > 0.9);
        }
    }

    /**
     * Every selection is made inside the folds, of the part each of them trains on, and has to keep the
     * attribute the rows give the label away through — and the outcome has to say which selection it was
     * measured under, since the report tells the runs apart by nothing else.
     */
    @Test
    public void testEveryFeatureSelectionCanBeMeasured() throws MlException {
        for (FeatureSelectionKind selection : FeatureSelectionKind.values()) {
            EvaluationOutcome outcome = evaluator.evaluate(data,
                    new ModelConfiguration(ClassifierKind.NAIVE_BAYES, BalancingKind.NONE, selection));
            assertEquals(selection, outcome.featureSelection());
            assertTrue("The separable rows defeated a model whose features were selected by "
                    + selection.getLabel(), outcome.accuracy() > 0.9);
        }
    }

    /**
     * Selecting attributes and balancing rows are applied one around the other, and have to be able to
     * be: SMOTE synthesises its rows over whichever attributes the selection kept.
     */
    @Test
    public void testASelectionCanBeMeasuredUnderEveryBalancingTechnique() throws MlException {
        Instances imbalanced = SyntheticInstances.separable(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS);
        for (BalancingKind balancing : BalancingKind.values()) {
            EvaluationOutcome outcome = evaluator.evaluate(imbalanced, new ModelConfiguration(
                    ClassifierKind.NAIVE_BAYES, balancing, FeatureSelectionKind.BACKWARD_SEARCH));
            assertEquals(balancing, outcome.balancing());
            assertEquals(FeatureSelectionKind.BACKWARD_SEARCH, outcome.featureSelection());
            assertTrue("The separable rows defeated a selecting model balanced by " + balancing.getLabel(),
                    outcome.accuracy() > 0.9);
        }
    }

    /**
     * The seed is fixed so that a figure can be quoted, which only holds if the same rows and the same
     * seed cut the same folds twice.
     */
    @Test
    public void testTwoRunsOfTheSameModelAgree() throws MlException {
        EvaluationOutcome first = evaluator.evaluate(data, RANDOM_FOREST);
        EvaluationOutcome second = evaluator.evaluate(data, RANDOM_FOREST);
        assertEquals(first.accuracy(), second.accuracy(), TOLERANCE);
        assertEquals(first.precision(), second.precision(), TOLERANCE);
        assertEquals(first.recall(), second.recall(), TOLERANCE);
        assertEquals(first.fMeasure(), second.fMeasure(), TOLERANCE);
        assertEquals(first.areaUnderRoc(), second.areaUnderRoc(), TOLERANCE);
        assertEquals(first.kappa(), second.kappa(), TOLERANCE);
        assertEquals(first.npofb20(), second.npofb20(), TOLERANCE);
    }

    /**
     * The folds are cut here rather than by Weka, so that every prediction can be paired with the row it
     * was of — and cut exactly as Weka cuts them, run after run, which is what this holds the evaluator
     * to: every figure Weka computes has to come out as the mean of as many runs of
     * {@code crossValidateModel}, each drawing from the seed plus the number of the run, to the last
     * digit, for every model and under the techniques that draw random numbers of their own. The rows
     * are noise, so that a figure is no round number a mistake could land on by chance.
     */
    @Test
    public void testTheFiguresAreTheMeanOfWekasOwnCrossValidations() throws Exception {
        Instances noise = SyntheticInstances.imbalanced(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS);
        for (ModelConfiguration configuration : List.of(IBK, NAIVE_BAYES, RANDOM_FOREST,
                new ModelConfiguration(ClassifierKind.RANDOM_FOREST, BalancingKind.SMOTE,
                        FeatureSelectionKind.BACKWARD_SEARCH))) {
            assertTheFiguresAreTheMeanOfWekas(noise, configuration, settings);
        }
    }

    /**
     * A validation run once is the one the evaluator ran before it ran any more: its folds are drawn
     * from the seed itself, so a figure quoted from a single run is still the one it reports.
     */
    @Test
    public void testASingleRunIsWekasOwnCrossValidationOverTheSeed() throws Exception {
        Instances noise = SyntheticInstances.imbalanced(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS);
        MlSettings once = runOnce(settings);
        assertTheFiguresAreTheMeanOfWekas(noise, RANDOM_FOREST, once);
    }

    /**
     * @param repeated settings validating some number of times
     * @return the same settings, validating once
     */
    private static MlSettings runOnce(MlSettings repeated) {
        return new MlSettings(repeated.classifiers(), repeated.balancingTechniques(),
                repeated.featureSelectionTechniques(), repeated.folds(), 1, repeated.seed(),
                repeated.positiveClass(), repeated.threads(), repeated.randomForestIterations(),
                repeated.ibkNeighbours(), repeated.infoGainAttributes(), repeated.sizeAttribute());
    }

    /**
     * Holds the evaluator to the mean of the runs of {@code crossValidateModel} the settings ask for, the
     * first drawing from the seed and every later one from the next number.
     *
     * @param data          the rows to validate over
     * @param configuration the model to validate
     * @param runSettings   how many folds to cut, how many times, and from which seed
     * @throws Exception if Weka cannot validate the model
     */
    private static void assertTheFiguresAreTheMeanOfWekas(Instances data, ModelConfiguration configuration,
                                                          MlSettings runSettings) throws Exception {
        WekaClassifierFactory factory = new WekaClassifierFactory(runSettings);
        int buggy = data.classAttribute().indexOfValue(SyntheticInstances.BUGGY);
        int runs = runSettings.repetitions();
        double[] sums = new double[6];
        for (int run = 0; run < runs; run++) {
            Evaluation weka = new Evaluation(data);
            weka.crossValidateModel(factory.build(configuration), data, runSettings.folds(),
                    new Random((long) runSettings.seed() + run));
            sums[0] += weka.pctCorrect() / 100;
            sums[1] += weka.precision(buggy);
            sums[2] += weka.recall(buggy);
            sums[3] += weka.fMeasure(buggy);
            sums[4] += weka.areaUnderROC(buggy);
            sums[5] += weka.kappa();
        }
        EvaluationOutcome outcome =
                new CrossValidatingEvaluator(factory, runSettings).evaluate(data, configuration);
        String model = configuration.describe();
        assertEquals(model, runs, outcome.repetitions());
        assertEquals(model, sums[0] / runs, outcome.accuracy(), TOLERANCE);
        assertEquals(model, sums[1] / runs, outcome.precision(), TOLERANCE);
        assertEquals(model, sums[2] / runs, outcome.recall(), TOLERANCE);
        assertEquals(model, sums[3] / runs, outcome.fMeasure(), TOLERANCE);
        assertEquals(model, sums[4] / runs, outcome.areaUnderRoc(), TOLERANCE);
        assertEquals(model, sums[5] / runs, outcome.kappa(), TOLERANCE);
    }

    /**
     * The runs differ only in how the rows were shuffled into folds, so a model whose figures moved not
     * at all between them would mean every run cut the same folds, and the mean is of one run counted
     * several times over.
     */
    @Test
    public void testTheRunsAreCutOutOfDifferentShuffles() throws MlException {
        Instances noise = SyntheticInstances.imbalanced(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS);
        MlSettings once = runOnce(settings);
        EvaluationOutcome single =
                new CrossValidatingEvaluator(new WekaClassifierFactory(once), once).evaluate(noise, IBK);
        EvaluationOutcome repeated = evaluator.evaluate(noise, IBK);
        assertNotEquals("Every run cut the same folds", single.areaUnderRoc(), repeated.areaUnderRoc(),
                TOLERANCE);
    }

    /**
     * The buggy rows give themselves away, so a model ranking the classes by how likely it finds them
     * buggy puts them first, and a reviewer reading a fifth of the code in that order finds them all:
     * they are a tenth of the rows, and of about a tenth of the size.
     */
    @Test
    public void testNPofB20FindsTheBuggyRowsAModelRanksFirst() throws MlException {
        Instances separable = SyntheticInstances.separable(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS / 2);
        EvaluationOutcome outcome = evaluator.evaluate(separable, NAIVE_BAYES);
        assertTrue("The buggy rows were not ranked first: " + outcome.npofb20(), outcome.npofb20() > 0.9);
    }

    /**
     * A model answering the same for every row ranks the classes by their size alone, which tells
     * nothing of the label: the share it finds is whatever the smallest fifth of the code happens to
     * hold, and is still a share.
     */
    @Test
    public void testNPofB20OfAModelThatRanksNothingIsStillAShare() throws MlException {
        Instances imbalanced = SyntheticInstances.imbalanced(IMBALANCED_ROWS, IMBALANCED_BUGGY_ROWS);
        ModelFactory alwaysNotBuggy = configuration -> new ZeroR();
        EvaluationOutcome outcome = new CrossValidatingEvaluator(alwaysNotBuggy, settings)
                .evaluate(imbalanced, NAIVE_BAYES);
        assertTrue(outcome.npofb20() >= 0 && outcome.npofb20() <= 1);
    }

    /**
     * NPofB20 charges an inspection by the size of the class, so a dataset without the configured size
     * attribute has to fail rather than rank by something else.
     */
    @Test
    public void testADatasetWithoutTheSizeAttributeCannotBeMeasured() {
        MlSettings unsized = new MlSettings(settings.classifiers(), settings.balancingTechniques(),
                settings.featureSelectionTechniques(), settings.folds(), settings.repetitions(), settings.seed(),
                settings.positiveClass(), settings.threads(), settings.randomForestIterations(),
                settings.ibkNeighbours(), settings.infoGainAttributes(), "LOC");
        ModelEvaluator misreading = new CrossValidatingEvaluator(new WekaClassifierFactory(unsized), unsized);
        MlException thrown = assertThrows(MlException.class, () -> misreading.evaluate(data, NAIVE_BAYES));
        assertTrue(thrown.getMessage().contains("LOC"));
    }

    /**
     * A class of unknown size can be neither placed in a ranking by density nor charged to the budget.
     */
    @Test
    public void testARowOfUnknownSizeCannotBeMeasured() {
        data.instance(0).setMissing(data.attribute(SyntheticInstances.SIZE));
        assertThrows(MlException.class, () -> evaluator.evaluate(data, NAIVE_BAYES));
    }

    /**
     * The instances are shuffled to cut the folds, which would reorder the copy the caller holds — and
     * the caller measures every model on that same copy.
     */
    @Test
    public void testTheInstancesItWasGivenAreLeftAsTheyWere() throws MlException {
        Instances before = new Instances(data);
        evaluator.evaluate(data, NAIVE_BAYES);
        assertEquals(before.numInstances(), data.numInstances());
        for (int i = 0; i < before.numInstances(); i++) {
            assertEquals(before.instance(i).toString(), data.instance(i).toString());
        }
    }

    /**
     * A label that never takes the configured value leaves precision, recall, F1 and AUC measuring
     * nothing, which has to fail rather than report the figures of whichever class happens to be first.
     */
    @Test
    public void testALabelWithoutTheConfiguredBuggyClassCannotBeMeasured() {
        MlSettings misconfigured = SyntheticInstances.settings(ClassifierKind.NAIVE_BAYES, "yes");
        ModelEvaluator misreading =
                new CrossValidatingEvaluator(new WekaClassifierFactory(misconfigured), misconfigured);
        MlException thrown =
                assertThrows(MlException.class,
                        () -> misreading.evaluate(data, NAIVE_BAYES));
        assertTrue(thrown.getMessage().contains("yes"));
    }

}
