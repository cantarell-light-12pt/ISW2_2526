package it.uniroma2.dicii.isw2;

import it.uniroma2.dicii.isw2.dataset.DatasetSaver;
import it.uniroma2.dicii.isw2.dataset.exception.DatasetException;
import it.uniroma2.dicii.isw2.dataset.impl.WekaCsvDatasetReader;
import it.uniroma2.dicii.isw2.dataset.impl.WekaCsvDatasetSaver;
import it.uniroma2.dicii.isw2.ml.DatasetPredictor;
import it.uniroma2.dicii.isw2.ml.LabelCorrelationAnalyzer;
import it.uniroma2.dicii.isw2.ml.MlSettings;
import it.uniroma2.dicii.isw2.ml.ModelTrainer;
import it.uniroma2.dicii.isw2.ml.SmellDatasetBuilder;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.impl.CsvCorrelationReportWriter;
import it.uniroma2.dicii.isw2.ml.impl.CsvWhatIfReportWriter;
import it.uniroma2.dicii.isw2.ml.impl.SpearmanCorrelationAnalyzer;
import it.uniroma2.dicii.isw2.ml.impl.WekaClassifierFactory;
import it.uniroma2.dicii.isw2.ml.impl.WekaDatasetPredictor;
import it.uniroma2.dicii.isw2.ml.impl.WekaModelTrainer;
import it.uniroma2.dicii.isw2.ml.impl.WekaSmellDatasetBuilder;
import it.uniroma2.dicii.isw2.ml.model.LabelCorrelation;
import it.uniroma2.dicii.isw2.ml.model.ModelConfiguration;
import it.uniroma2.dicii.isw2.ml.model.Predictions;
import it.uniroma2.dicii.isw2.ml.model.SmellGate;
import it.uniroma2.dicii.isw2.ml.model.SmellPrevention;
import it.uniroma2.dicii.isw2.properties.PropertiesManager;
import lombok.extern.slf4j.Slf4j;
import weka.classifiers.Classifier;
import weka.core.Instances;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the datasets the what-if study on the code smells is run over, and trains the model it predicts
 * them with: how many of the buggy classes could have been spared, had they held no smell.
 * <p>
 * Everything starts from <b>A</b>, the dataset the models are studied on: the trimmed dataset
 * {@link MlWorkflow} writes, read back as it is rather than trimmed again out of the whole one, so that
 * the two workflows study the very same rows and {@link MlWorkflow} has to have run first.
 * <p>
 * Before anything is built out of it, A is asked how strongly each of its metrics moves with the label:
 * Spearman's rank correlation of every metric with whether the class is buggy, written to
 * {@code <project>-spearman.csv}, one row per metric. That is what the study is to be read against: a
 * model can only be moved by zeroing the smells as far as it relies on them, and it can only rely on them
 * as far as they tell the buggy classes apart, which the size and history metrics may do better.
 * <p>
 * Out of A then come:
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
 * Last, that model predicts A, B+, C and every B_G, and the study counts, per gate, the classes it takes
 * for buggy in A and for clean in B_G: those the gate could have spared. They are reported in total, as a
 * share of every class it takes for buggy in A, and as a share of the preventable ones, those it takes for
 * buggy in B+ — zeroing the smells of a class holding none changes nothing about it. Every count is of
 * the model's answers, since the label of a class as it would read with no smell was never observed; the
 * labels of each dataset are logged beside them all the same. The counts are written to
 * {@code <project>-whatif.csv}, one row per gate.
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
    private static final String REPORT_SUFFIX = "-whatif.csv";
    private static final String CORRELATION_SUFFIX = "-spearman.csv";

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
            correlate(a, settings.positiveClass());
            log.info("Spearman correlation computed successfully!");
            WhatIfDatasets datasets = buildDatasets(a, settings.positiveClass());
            log.info("What-if datasets built successfully!");
            Classifier model = train(a, settings);
            log.info("What-if model trained successfully!");
            predict(model, datasets, settings.positiveClass());
            log.info("What-if datasets predicted successfully!");
        } catch (DatasetException e) {
            log.error("Error reading the dataset, or writing the ones built out of it", e);
        } catch (MlException e) {
            log.error("Error correlating the metrics with the label, building the what-if datasets, "
                    + "training the model on them or predicting them", e);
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
     * Measures how strongly each metric of A moves with the label, logs the metrics from the strongest
     * correlation down, whatever its sign, and writes them in the order A holds them.
     *
     * @param a             the dataset the models are studied on, with the columns naming each row
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     * @throws DatasetException if the columns naming the rows cannot be dropped
     * @throws MlException      if a metric is not a number, or the report cannot be written
     */
    private void correlate(Instances a, String positiveClass) throws DatasetException, MlException {
        Instances rows = WekaCsvDatasetReader.withoutIdentityColumns(
                datasetDirectory.resolve(projectName + MlWorkflow.TRIMMED_SUFFIX), a);
        LabelCorrelationAnalyzer analyzer = new SpearmanCorrelationAnalyzer(positiveClass);
        List<LabelCorrelation> correlations = analyzer.correlate(rows);
        List<LabelCorrelation> ranked = new ArrayList<>(correlations);
        ranked.sort(Comparator.comparingDouble(WhatIfWorkflow::strength).reversed());
        for (LabelCorrelation correlation : ranked) {
            log.info("Spearman's rho of {} with {}: {} over {} rows", correlation.metric(),
                    rows.classAttribute().name(), decimal(correlation.rho()), correlation.rows());
        }
        CsvCorrelationReportWriter.write(datasetDirectory.resolve(projectName + CORRELATION_SUFFIX),
                correlations);
    }

    /**
     * Builds B+, C and every B_G out of A, and writes them, A included.
     *
     * @param a             the dataset the others are built from
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     * @return the datasets built, A included, with the columns naming each row still on them
     * @throws DatasetException if a dataset cannot be written
     * @throws MlException      if A does not count the smells of every row, or B+ and C do not split it
     */
    private WhatIfDatasets buildDatasets(Instances a, String positiveClass) throws DatasetException, MlException {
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
        Map<SmellGate, Instances> gated = new EnumMap<>(SmellGate.class);
        for (SmellGate gate : SmellGate.values()) {
            Instances gatedData = builder.gated(a, gate);
            save(gatedData, gatedName(gate), gatedSuffix(gate), positiveClass);
            gated.put(gate, gatedData);
        }
        return new WhatIfDatasets(a, withSmells, withoutSmells, Collections.unmodifiableMap(gated));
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
     * Predicts every what-if dataset with the model trained on A, and counts, per gate, how many of the
     * classes it takes for buggy the gate could have spared.
     *
     * @param model         the model trained on A
     * @param datasets      the datasets to predict, with the columns naming each row still on them
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     * @throws DatasetException if the columns naming the rows of a dataset cannot be dropped
     * @throws MlException      if the model cannot predict a dataset, or the report cannot be written
     */
    private void predict(Classifier model, WhatIfDatasets datasets, String positiveClass)
            throws DatasetException, MlException {
        DatasetPredictor predictor = new WekaDatasetPredictor(positiveClass);
        Predictions a = predictDataset(predictor, model, datasets.a(), "A", A_SUFFIX);
        Predictions withSmells = predictDataset(predictor, model, datasets.withSmells(), "B+", B_PLUS_SUFFIX);
        predictDataset(predictor, model, datasets.withoutSmells(), "C", C_SUFFIX);
        List<SmellPrevention> preventions = new ArrayList<>();
        for (SmellGate gate : SmellGate.values()) {
            String datasetName = gatedName(gate);
            Predictions gated = predictDataset(predictor, model, datasets.gated().get(gate), datasetName,
                    gatedSuffix(gate));
            SmellPrevention prevention = SmellPrevention.of(gate, a, withSmells, gated);
            String preventedShare = percent(prevention.preventedShare());
            String preventableShare = percent(prevention.preventableShare());
            log.info("Gate {} (zeroing {}): {} of the {} classes predicted buggy in A are predicted clean in "
                            + "{}, i.e. {} of them and {} of the {} preventable ones, predicted buggy in B+; "
                            + "{} classes predicted clean in A are predicted buggy in {}",
                    gate.getLabel(), gate.zeroedMetrics(), prevention.prevented(), prevention.predictedBuggy(),
                    datasetName, preventedShare, preventableShare, prevention.preventable(),
                    prevention.introduced(), datasetName);
            preventions.add(prevention);
        }
        CsvWhatIfReportWriter.write(datasetDirectory.resolve(projectName + REPORT_SUFFIX), preventions);
    }

    /**
     * Predicts one dataset with the model trained on A, and logs how many of its rows are buggy, by the
     * label and by the model.
     *
     * @param predictor what asks the model
     * @param model     the model trained on A
     * @param data      the dataset to predict, with the columns naming each row still on it
     * @param name      what the study calls the dataset
     * @param suffix    what its file is named with, after the project, named in the report of a failure
     * @return what the model answered about each row
     * @throws DatasetException if the columns naming the rows cannot be dropped
     * @throws MlException      if the model cannot predict the dataset
     */
    private Predictions predictDataset(DatasetPredictor predictor, Classifier model, Instances data,
                                       String name, String suffix) throws DatasetException, MlException {
        Instances rows = WekaCsvDatasetReader.withoutIdentityColumns(
                datasetDirectory.resolve(projectName + suffix), data);
        Predictions predictions = predictor.predict(model, rows);
        log.info("Dataset {}: {} rows, {} of them buggy and {} predicted buggy", name, predictions.rows(),
                predictions.actualBuggy(), predictions.predictedBuggy());
        return predictions;
    }

    /**
     * @param gate a quality gate
     * @return what the study calls the dataset it builds
     */
    private static String gatedName(SmellGate gate) {
        return GATED_PREFIX + gate.getLabel();
    }

    /**
     * @param gate a quality gate
     * @return what the file of the dataset it builds is named with, after the project
     */
    private static String gatedSuffix(SmellGate gate) {
        return "-" + gatedName(gate) + DATASET_SUFFIX;
    }

    /**
     * @param share a share, possibly not a number
     * @return how it reads in the log
     */
    private static String percent(double share) {
        return Double.isFinite(share) ? String.format(Locale.ROOT, "%.2f%%", share * 100) : "n/a";
    }

    /**
     * @param correlation how a metric moves with the label
     * @return how strongly it does, whatever the sign, below every other if it cannot be told: not a
     * number would otherwise rank above every figure that is one
     */
    private static double strength(LabelCorrelation correlation) {
        return Double.isNaN(correlation.rho()) ? -1 : Math.abs(correlation.rho());
    }

    /**
     * @param value a figure, possibly not a number
     * @return how it reads in the log
     */
    private static String decimal(double value) {
        return Double.isFinite(value) ? String.format(Locale.ROOT, "%.4f", value) : "n/a";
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

    /**
     * The datasets the what-if study is run over, each with the columns naming its rows still on it.
     *
     * @param a             the dataset the models are studied on
     * @param withSmells    B+, the rows of A holding a smell
     * @param withoutSmells C, the rows of A holding none
     * @param gated         every B_G, by the gate it was passed through
     */
    private record WhatIfDatasets(Instances a, Instances withSmells, Instances withoutSmells,
                                  Map<SmellGate, Instances> gated) {
    }

}
