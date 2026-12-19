package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.ModelTrainer;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.BalancingKind;
import it.uniroma2.dicii.isw2.ml.model.ClassifierKind;
import it.uniroma2.dicii.isw2.ml.model.ModelConfiguration;
import org.junit.Before;
import org.junit.Test;
import weka.classifiers.Classifier;
import weka.core.Instances;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks that the model handed over is trained, built as the factory builds it, and that the rows it was
 * trained on are left as they were handed in.
 */
public class WekaModelTrainerTest {

    private static final int ROWS = 60;
    private static final int BUGGY_ROWS = 15;

    /**
     * What the what-if study trains: a forest, its rows neither balanced nor reduced.
     */
    private static final ModelConfiguration FOREST =
            SyntheticInstances.configuration(ClassifierKind.RANDOM_FOREST, BalancingKind.NONE);

    private ModelTrainer trainer;

    @Before
    public void setUp() {
        trainer = new WekaModelTrainer(new WekaClassifierFactory(
                SyntheticInstances.settings(ClassifierKind.RANDOM_FOREST, SyntheticInstances.BUGGY)));
    }

    /**
     * The signal attribute gives the label away, so a trained model answers every row it was trained on
     * right, and an untrained one could not answer at all.
     */
    @Test
    public void testTheModelHandedOverIsTrained() throws Exception {
        Instances data = SyntheticInstances.separable(ROWS, BUGGY_ROWS);
        Classifier model = trainer.train(data, FOREST);
        for (int i = 0; i < data.numInstances(); i++) {
            assertEquals("Row " + i + " was answered wrong", data.instance(i).classValue(),
                    model.classifyInstance(data.instance(i)), 0);
        }
    }

    /**
     * Built by the same factory the cross-validation builds its models with, wrapping included, so that
     * it is the model the comparison measured.
     */
    @Test
    public void testTheModelIsBuiltAsTheFactoryBuildsIt() throws MlException {
        Classifier model = trainer.train(SyntheticInstances.separable(ROWS, BUGGY_ROWS), FOREST);
        assertTrue("The forest was not trained through its balancing", model instanceof BalancedClassifier);
    }

    /**
     * The rows trained on are what the predictions are compared with afterwards, so even a model whose
     * balancing resamples them must not write into them.
     */
    @Test
    public void testTheRowsTrainedOnAreNotWrittenInto() throws MlException {
        Instances data = SyntheticInstances.separable(ROWS, BUGGY_ROWS);
        Instances before = new Instances(data);
        trainer.train(data, SyntheticInstances.configuration(ClassifierKind.RANDOM_FOREST,
                BalancingKind.UNDERSAMPLING));
        assertEquals(before.numInstances(), data.numInstances());
        for (int i = 0; i < data.numInstances(); i++) {
            assertEquals("Row " + i + " was written into", before.instance(i).toString(),
                    data.instance(i).toString());
        }
    }

    @Test
    public void testADatasetWithNoRowIsRefused() {
        Instances empty = new Instances(SyntheticInstances.separable(ROWS, BUGGY_ROWS), 0);
        assertThrows(MlException.class, () -> trainer.train(empty, FOREST));
    }

    @Test
    public void testADatasetWithNoLabelIsRefused() {
        Instances unlabelled = SyntheticInstances.separable(ROWS, BUGGY_ROWS);
        unlabelled.setClassIndex(-1);
        assertThrows(MlException.class, () -> trainer.train(unlabelled, FOREST));
    }

}
