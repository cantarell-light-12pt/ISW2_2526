package it.uniroma2.dicii.isw2;

import it.uniroma2.dicii.isw2.dataset.DatasetSaver;
import it.uniroma2.dicii.isw2.dataset.exception.DatasetException;
import it.uniroma2.dicii.isw2.dataset.impl.WekaCsvDatasetReader;
import it.uniroma2.dicii.isw2.dataset.impl.WekaCsvDatasetSaver;
import it.uniroma2.dicii.isw2.ml.MlSettings;
import it.uniroma2.dicii.isw2.ml.ModelTrainer;
import it.uniroma2.dicii.isw2.ml.SmellDatasetBuilder;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.impl.WekaClassifierFactory;
import it.uniroma2.dicii.isw2.ml.impl.WekaModelTrainer;
import it.uniroma2.dicii.isw2.ml.impl.WekaSmellDatasetBuilder;
import it.uniroma2.dicii.isw2.ml.model.ModelConfiguration;
import it.uniroma2.dicii.isw2.ml.model.SmellGate;
import it.uniroma2.dicii.isw2.properties.PropertiesManager;
import lombok.extern.slf4j.Slf4j;
import weka.classifiers.Classifier;
import weka.core.Instances;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Builds the datasets the what-if study on the code smells is run over, and trains the model it predicts
 * them with: how many of the buggy classes could have been spared, had they held no smell.
 * <p>
 * Everything starts from <b>A</b>, the dataset the models are studied on: the trimmed dataset
 * {@link MlWorkflow} writes, read back as it is rather than trimmed again out of the whole one, so that
 * the two workflows study the very same rows and {@link MlWorkflow} has to have run first. Out of it
 * come:
 * <ul>
 *     <li><b>B+</b>, the rows of A counting at least one smell, of any severity;</li>
 *     <li><b>C</b>, the rows of A counting none, so that B+ and C split A in two;</li>
 *     <li><b>B_G</b>, one per {@link SmellGate}: every row of A, with the smells the gate covers counted
 *     as zero — the classes as they would read had the project kept those smells out.</li>
 * </ul>
 * Each is written beside the whole dataset, as {@code <project>-A.csv}, {@code <project>-Bplus.csv},
 * {@code <project>-C.csv} and {@code <project>-B_<gate>.csv}, with the columns naming each row still on
 * it, since what the study counts in the end are classes.
 * <p>
 * The model the study predicts with is then trained on the whole of A: the one configured through
 * {@code project.ml.whatIf.*} — a random forest, its training rows neither balanced nor reduced to a
 * selection of their attributes — built by the same factory {@link MlWorkflow} cross-validates its models
 * with, and trained on A without the columns naming each row, as every model of that workflow is.
 * <p>
 * A second entry point rather than a step of {@link MlWorkflow}: building these takes seconds, choosing
 * the classifier a quarter of an hour.
 */
@Slf4j
public class WhatIfWorkflow {

    private static final String DATASET_SUFFIX = ".csv";
    private static final String A_SUFFIX = "-A.csv";
    private static final String B_PLUS_SUFFIX = "-Bplus.csv";
    private static final String C_SUFFIX = "-C.csv";
    private static final String GATED_PREFIX = "B_";

    private final String projectName;
    private final Path datasetDirectory;
    private final DatasetSaver saver = new WekaCsvDatasetSaver();
    private final SmellDatasetBuilder builder = new WekaSmellDatasetBuilder();

    public WhatIfWorkflow() {
        this.projectName = PropertiesManager.getInstance().getProperty("project.name");
        this.datasetDirectory = Path.of(
                PropertiesManager.getInstance().getProperty("project.dataset.outputDirectory"));
    }

    public void execute() {
        try {
            MlSettings settings = MlSettings.load();
            Instances a = trimmedDataset();
            buildDatasets(a, settings.positiveClass());
            log.info("What-if datasets built successfully!");
            train(a, settings);
            log.info("What-if model trained successfully!");
        } catch (DatasetException e) {
            log.error("Error reading the dataset, or writing the ones built out of it", e);
        } catch (MlException e) {
            log.error("Error building the what-if datasets, or training the model on them", e);
        }
    }

    /**
     * @return A: the rows of the releases the models are studied on, with the columns naming them
     * @throws DatasetException if the trimmed dataset has not been written yet, or cannot be read
     */
    private Instances trimmedDataset() throws DatasetException {
        return new WekaCsvDatasetReader().readRetainingIdentity(
                datasetDirectory.resolve(projectName + MlWorkflow.TRIMMED_SUFFIX));
    }

    /**
     * Builds B+, C and every B_G out of A, and writes them, A included.
     *
     * @param a             the dataset the others are built from
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     * @throws DatasetException if a dataset cannot be written
     * @throws MlException      if A does not count the smells of every row, or B+ and C do not split it
     */
    private void buildDatasets(Instances a, String positiveClass) throws DatasetException, MlException {
        Instances withSmells = builder.withSmells(a);
        Instances withoutSmells = builder.withoutSmells(a);
        if (withSmells.numInstances() + withoutSmells.numInstances() != a.numInstances()) {
            throw new MlException("The " + withSmells.numInstances() + " rows with a smell and the "
                    + withoutSmells.numInstances() + " without one do not add up to the "
                    + a.numInstances() + " rows of the dataset they were split out of");
        }
        save(a, "A", A_SUFFIX, positiveClass);
        save(withSmells, "B+", B_PLUS_SUFFIX, positiveClass);
        save(withoutSmells, "C", C_SUFFIX, positiveClass);
        for (SmellGate gate : SmellGate.values()) {
            String name = GATED_PREFIX + gate.getLabel();
            save(builder.gated(a, gate), name, "-" + name + DATASET_SUFFIX, positiveClass);
        }
    }

    /**
     * Trains the configured model on every row of A, without the columns naming them: a model has
     * nothing to learn from which release a class belongs to or what it is called, and the rows it will
     * be asked about are A's, or built out of them, under the same names.
     *
     * @param a        the dataset to train on, with the columns naming each row still on it
     * @param settings how the models are built: the size of the forest, its seed and its threads
     * @return the trained model, which the what-if datasets are predicted with
     * @throws DatasetException if the columns naming the rows cannot be dropped
     * @throws MlException      if the configured model names nothing, or cannot be trained on A
     */
    private Classifier train(Instances a, MlSettings settings) throws DatasetException, MlException {
        ModelConfiguration configuration = MlSettings.whatIfModel();
        Instances rows = WekaCsvDatasetReader.withoutIdentityColumns(
                datasetDirectory.resolve(projectName + A_SUFFIX), a);
        log.info("Training {} on the {} rows of dataset A, described by {} metrics", configuration.describe(),
                rows.numInstances(), rows.numAttributes() - 1);
        ModelTrainer trainer = new WekaModelTrainer(new WekaClassifierFactory(settings));
        long start = System.nanoTime();
        Classifier model = trainer.train(rows, configuration);
        log.info("{} trained in {} ms", configuration.describe(),
                Duration.ofNanos(System.nanoTime() - start).toMillis());
        return model;
    }

    /**
     * Writes a dataset beside the whole one, and logs how many of its rows are buggy.
     *
     * @param data          the rows to write
     * @param name          what the study calls the dataset
     * @param suffix        what its file is named with, after the project
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     * @throws DatasetException if it cannot be written
     */
    private void save(Instances data, String name, String suffix, String positiveClass) throws DatasetException {
        saver.save(data, datasetDirectory.resolve(projectName + suffix));
        log.info("Dataset {}: {} rows, {} of them buggy", name, data.numInstances(),
                buggyRows(data, positiveClass));
    }

    /**
     * @param data          the rows to count in
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     * @return how many of them carry it
     */
    private static int buggyRows(Instances data, String positiveClass) {
        int buggy = data.classAttribute().indexOfValue(positiveClass);
        int count = 0;
        for (int i = 0; i < data.numInstances(); i++) {
            if (!data.instance(i).classIsMissing() && (int) data.instance(i).classValue() == buggy) {
                count++;
            }
        }
        return count;
    }

}
