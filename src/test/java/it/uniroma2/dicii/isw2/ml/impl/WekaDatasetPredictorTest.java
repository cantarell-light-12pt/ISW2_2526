package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.DatasetPredictor;
import it.uniroma2.dicii.isw2.ml.ModelTrainer;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.BalancingKind;
import it.uniroma2.dicii.isw2.ml.model.ClassifierKind;
import it.uniroma2.dicii.isw2.ml.model.Predictions;
import org.junit.Before;
import org.junit.Test;
import weka.classifiers.Classifier;
import weka.core.Instances;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/**
 * Checks that the answers of a model are read off the buggy class by its value, row by row, and that the
 * rows predicted are left as they were handed in.
 */
public class WekaDatasetPredictorTest {

    private static final int ROWS = 60;
    private static final int BUGGY_ROWS = 15;

    private final DatasetPredictor predictor = new WekaDatasetPredictor(SyntheticInstances.BUGGY);

    private Instances data;
    private Classifier model;

    @Before
    public void setUp() throws MlException {
        data = SyntheticInstances.separable(ROWS, BUGGY_ROWS);
        ModelTrainer trainer = new WekaModelTrainer(new WekaClassifierFactory(
                SyntheticInstances.settings(ClassifierKind.RANDOM_FOREST, SyntheticInstances.BUGGY)));
        model = trainer.train(data, SyntheticInstances.configuration(ClassifierKind.RANDOM_FOREST,
                BalancingKind.NONE));
    }

    /**
     * The signal gives the label away, so the model answers every row it was trained on right, and the
     * buggy rows it finds are exactly the labelled ones — which only holds if the buggy class was read off
     * its value, since it is the second value of the label.
     */
    @Test
    public void testEveryRowIsReadOffTheBuggyClass() throws MlException {
        Predictions predictions = predictor.predict(model, data);

        assertEquals(ROWS, predictions.rows());
        assertEquals(BUGGY_ROWS, predictions.actualBuggy());
        assertEquals(BUGGY_ROWS, predictions.predictedBuggy());
        int buggy = data.classAttribute().indexOfValue(SyntheticInstances.BUGGY);
        for (int i = 0; i < ROWS; i++) {
            assertEquals("Row " + i + " was read wrong", (int) data.instance(i).classValue() == buggy,
                    predictions.isPredictedBuggy(i));
        }
    }

    /**
     * Raising the signal of every row past the threshold makes the model call each of them buggy, whatever
     * the label says: the answers are the model's, not the labels'.
     */
    @Test
    public void testTheAnswersAreTheModelsAndNotTheLabels() throws MlException {
        Instances raised = new Instances(data);
        int signal = raised.attribute(SyntheticInstances.SIGNAL).index();
        for (int i = 0; i < raised.numInstances(); i++) {
            raised.instance(i).setValue(signal, 20);
        }

        Predictions predictions = predictor.predict(model, raised);

        assertEquals(BUGGY_ROWS, predictions.actualBuggy());
        assertEquals(ROWS, predictions.predictedBuggy());
    }

    @Test
    public void testTheRowsPredictedAreNotWrittenInto() throws MlException {
        Instances before = new Instances(data);

        predictor.predict(model, data);

        assertEquals(before.numInstances(), data.numInstances());
        for (int i = 0; i < data.numInstances(); i++) {
            assertEquals("Row " + i + " was written into", before.instance(i).toString(),
                    data.instance(i).toString());
        }
    }

    @Test
    public void testADatasetWithNoLabelIsRefused() {
        Instances unlabelled = new Instances(data);
        unlabelled.setClassIndex(-1);
        assertThrows(MlException.class, () -> predictor.predict(model, unlabelled));
    }

    @Test
    public void testALabelWithNoBuggyValueIsRefused() {
        DatasetPredictor elsewhere = new WekaDatasetPredictor("buggy");
        assertThrows(MlException.class, () -> elsewhere.predict(model, data));
    }

    @Test
    public void testAnUnlabelledRowIsRefused() {
        Instances missing = new Instances(data);
        missing.instance(3).setClassMissing();
        assertThrows(MlException.class, () -> predictor.predict(model, missing));
    }

}
