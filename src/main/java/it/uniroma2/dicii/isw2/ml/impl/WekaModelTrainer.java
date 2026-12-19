package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.ModelFactory;
import it.uniroma2.dicii.isw2.ml.ModelTrainer;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.ModelConfiguration;
import weka.classifiers.Classifier;
import weka.core.Instances;

/**
 * Trains a Weka model built by a {@link ModelFactory}, the same factory the cross-validation builds its
 * models with: the model trained here is then, to its seed, the one the comparison measured, only
 * trained on every row at once rather than on nine tenths of them at a time.
 * <p>
 * It is trained on a copy of the rows. Weka's classifiers are not meant to write into what they are
 * handed, but the balancing a configuration may wrap around one resamples it, and the rows handed in
 * are what the predictions are later compared with.
 */
public class WekaModelTrainer implements ModelTrainer {

    private final ModelFactory factory;

    public WekaModelTrainer(ModelFactory factory) {
        this.factory = factory;
    }

    @Override
    public Classifier train(Instances data, ModelConfiguration configuration) throws MlException {
        if (data.classIndex() < 0) {
            throw failure(configuration, data, "no attribute of it is set as the label to learn", null);
        }
        if (data.numInstances() == 0) {
            throw failure(configuration, data, "it holds no row", null);
        }
        Classifier model = factory.build(configuration);
        try {
            model.buildClassifier(new Instances(data));
        } catch (Exception e) {
            // Weka reports every failure to train as a bare Exception, which leaves nothing more
            // specific to catch
            throw failure(configuration, data, "the classifier refused its " + data.numInstances() + " rows", e);
        }
        return model;
    }

    /**
     * @param configuration the model that could not be trained
     * @param data          the rows it was to be trained on
     * @param reason        why it could not be
     * @param cause         what Weka reported, if it was Weka that refused
     * @return the exception reporting it
     */
    private static MlException failure(ModelConfiguration configuration, Instances data, String reason,
                                       Exception cause) {
        return new MlException("Unable to train " + configuration.describe() + " on " + data.relationName()
                + ": " + reason, cause);
    }

}
