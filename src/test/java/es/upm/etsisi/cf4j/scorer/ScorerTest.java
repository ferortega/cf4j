package es.upm.etsisi.cf4j.scorer;

import es.upm.etsisi.cf4j.data.DataModel;
import es.upm.etsisi.cf4j.data.DataSet;
import es.upm.etsisi.cf4j.data.TestUser;
import es.upm.etsisi.cf4j.data.types.DataSetEntry;
import es.upm.etsisi.cf4j.recommender.Recommender;
import es.upm.etsisi.cf4j.util.Maths;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScorerTest {

    private static final double DELTA = 1e-9;

    @TempDir Path tempDir;

    private DataModel dataModel;
    private Recommender dummyRecommender;

    @BeforeEach
    void setUp() {
        List<DataSetEntry> trainRatings =
                Arrays.asList(
                        new DataSetEntry("u1", "i1", 5.0),
                        new DataSetEntry("u2", "i2", 4.0),
                        new DataSetEntry("u3", "i3", 3.0));

        List<DataSetEntry> testRatings =
                Arrays.asList(
                        new DataSetEntry("u1", "i2", 3.0),
                        new DataSetEntry("u2", "i3", 5.0),
                        new DataSetEntry("u3", "i1", 2.0));

        DataSet inMemoryDataSet =
                new DataSet() {
                    @Override
                    public Iterator<DataSetEntry> getRatingsIterator() {
                        return trainRatings.iterator();
                    }

                    @Override
                    public int getNumberOfRatings() {
                        return trainRatings.size();
                    }

                    @Override
                    public Iterator<DataSetEntry> getTestRatingsIterator() {
                        return testRatings.iterator();
                    }

                    @Override
                    public int getNumberOfTestRatings() {
                        return testRatings.size();
                    }
                };

        dataModel = new DataModel(inMemoryDataSet);

        dummyRecommender =
                new Recommender(dataModel) {
                    @Override
                    public void fit() {}

                    @Override
                    public double predict(int userIndex, int itemIndex) {
                        return 3.0;
                    }
                };
    }

    @Test
    void fitComputesMeanStdAndConfidenceIntervals() {
        double[] assignedScores = {2.0, 4.0, 6.0};
        Scorer scorer = new FixedScoresScorer(dummyRecommender, assignedScores);
        scorer.fit();

        double expectedMean = Maths.arrayAverage(assignedScores);
        double expectedStd = Maths.arrayStandardDeviation(assignedScores);
        double expected95 = 1.96 * (expectedStd / Math.sqrt(3));
        double expected99 = 2.58 * (expectedStd / Math.sqrt(3));

        assertEquals(expectedMean, scorer.getScore(), DELTA);
        assertEquals(expectedMean, scorer.getScoreMean(), DELTA);
        assertEquals(expectedStd, scorer.getScoreStandardDeviation(), DELTA);
        assertEquals(expected95, scorer.get95ConfidenceIntervalMargin(), DELTA);
        assertEquals(expected99, scorer.get99ConfidenceIntervalMargin(), DELTA);
    }

    @Test
    void metricsIgnoreNaNValuesAndResetOnSubsequentFit() {
        double[] scoresWithNaN = {Double.NaN, 1.5, 3.0};
        MutableScoresScorer scorer = new MutableScoresScorer(dummyRecommender, scoresWithNaN);
        scorer.fit();

        double expectedMean = Maths.arrayAverage(scoresWithNaN);
        double expectedStd = Maths.arrayStandardDeviation(scoresWithNaN);
        double expected95 = 1.96 * (expectedStd / Math.sqrt(2));

        assertEquals(expectedMean, scorer.getScore(), DELTA);
        assertEquals(expected95, scorer.get95ConfidenceIntervalMargin(), DELTA);

        // Al volver a ejecutar fit() con todos los valores a NaN se descartan las puntuaciones previas
        scorer.setScores(new double[] {Double.NaN, Double.NaN, Double.NaN});
        scorer.fit();

        assertTrue(Double.isNaN(scorer.getScore()));
        assertTrue(Double.isNaN(scorer.get95ConfidenceIntervalMargin()));
    }

    @Test
    void exportResultsCreatesDirectoriesAndFormatsCsvWithAndWithoutHeader() throws IOException {
        double[] assignedScores = {0.25, 0.50, 0.75};
        Scorer scorer = new FixedScoresScorer(dummyRecommender, assignedScores);
        scorer.fit();

        Path defaultCsv = tempDir.resolve("nested/dir/results_default.csv");
        scorer.exportResults(defaultCsv.toString());

        List<String> defaultLines = Files.readAllLines(defaultCsv, StandardCharsets.UTF_8);
        assertEquals(4, defaultLines.size());
        assertEquals("testUserIndex,userId,FixedScoresScorer", defaultLines.get(0));
        assertEquals("0,u1,0.25", defaultLines.get(1));
        assertEquals("1,u2,0.5", defaultLines.get(2));
        assertEquals("2,u3,0.75", defaultLines.get(3));

        Path customCsv = tempDir.resolve("results_no_header.csv");
        scorer.exportResults(customCsv.toString(), ";", false);

        List<String> customLines = Files.readAllLines(customCsv, StandardCharsets.UTF_8);
        assertEquals(3, customLines.size());
        assertEquals("0;u1;0.25", customLines.get(0));
        assertEquals("1;u2;0.5", customLines.get(1));
        assertEquals("2;u3;0.75", customLines.get(2));
    }

    private static class FixedScoresScorer extends Scorer {
        private final double[] scores;

        FixedScoresScorer(Recommender recommender, double[] scores) {
            super(recommender);
            this.scores = scores;
        }

        @Override
        protected double getUserScore(TestUser testUser) {
            return scores[testUser.getTestUserIndex()];
        }
    }

    private static class MutableScoresScorer extends Scorer {
        private double[] scores;

        MutableScoresScorer(Recommender recommender, double[] scores) {
            super(recommender);
            this.scores = scores;
        }

        void setScores(double[] scores) {
            this.scores = scores;
        }

        @Override
        protected double getUserScore(TestUser testUser) {
            return scores[testUser.getTestUserIndex()];
        }
    }
}