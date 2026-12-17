package it.uniroma2.dicii.isw2;

import it.uniroma2.dicii.isw2.dataset.DatasetSaver;
import it.uniroma2.dicii.isw2.dataset.exception.DatasetException;
import it.uniroma2.dicii.isw2.dataset.impl.WekaCsvDatasetReader;
import it.uniroma2.dicii.isw2.dataset.impl.WekaCsvDatasetSaver;
import it.uniroma2.dicii.isw2.ml.MlSettings;
import it.uniroma2.dicii.isw2.ml.SmellDatasetBuilder;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.impl.ReleaseDatasetTrimmer;
import it.uniroma2.dicii.isw2.ml.impl.WekaSmellDatasetBuilder;
import it.uniroma2.dicii.isw2.ml.model.SmellGate;
import it.uniroma2.dicii.isw2.properties.PropertiesManager;
import lombok.extern.slf4j.Slf4j;
import weka.core.Instances;

import java.nio.file.Path;

/**
 * Builds the datasets the what-if study on the code smells is run over: how many of the buggy classes
 * could have been spared, had they held no smell.
 * <p>
 * Everything starts from <b>A</b>, the dataset the models are studied on: the whole dataset trimmed to
 * the earliest {@code project.ml.trimFraction} of its releases, by the same trimmer {@link MlWorkflow}
 * cuts it with, so that the two workflows study the same rows. Out of it come:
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
            Instances a = trimmedDataset(settings.positiveClass());
            buildDatasets(a, settings.positiveClass());
            log.info("What-if datasets built successfully!");
        } catch (DatasetException e) {
            log.error("Error reading the dataset, or writing the ones built out of it", e);
        } catch (MlException e) {
            log.error("Error building the what-if datasets", e);
        }
    }

    /**
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     * @return A: the rows of the releases the models are studied on, with the columns naming them
     * @throws DatasetException if the dataset cannot be read
     * @throws MlException      if it cannot be trimmed
     */
    private Instances trimmedDataset(String positiveClass) throws DatasetException, MlException {
        Path file = datasetDirectory.resolve(projectName + DATASET_SUFFIX);
        Instances whole = new WekaCsvDatasetReader().readRetainingIdentity(file);
        return new ReleaseDatasetTrimmer(MlSettings.trimFraction(), positiveClass, file).trim(whole);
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
