package es.upm.etsisi.cf4j.scorer;

import es.upm.etsisi.cf4j.data.TestUser;
import es.upm.etsisi.cf4j.recommender.Recommender;
import es.upm.etsisi.cf4j.util.Maths;
import es.upm.etsisi.cf4j.util.process.Parallelizer;
import es.upm.etsisi.cf4j.util.process.Partible;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Arrays;

/**
 * Abstract class used to simplify the evaluation of collaborative filtering based recommendation
 * models. To define a new quality measure, {@link #getUserScore(TestUser)} must be implemented.
 */
public abstract class Scorer {

  /** Recommender instance for which the quality measure is going to be computed */
  protected Recommender recommender;

  /** Stores the score of each test user */
  private double[] usersScores;

  /**
   * Creates a new quality measure
   *
   * @param recommender Recommender instance for which the quality measure is going to be computed
   */
  public Scorer(Recommender recommender) {
    this.recommender = recommender;
  }

  /** Computes the quality measure for every test user in parallel */
  public void fit() {
    Parallelizer.exec(recommender.getDataModel().getTestUsers(), new EvaluateUsers());
  }

  /**
   * Computes the quality measure value for a single test user
   *
   * @param testUser Test user to evaluate
   * @return Quality measure score for the given test user
   */
  protected abstract double getUserScore(TestUser testUser);

  /**
   * Gets the global quality measure score across all test users (alias of {@link #getScoreMean()})
   *
   * @return Mean score of all test users
   */
  public double getScore() {
    return this.getScoreMean();
  }

  /**
   * Gets the arithmetic mean of the test users' scores, ignoring {@code NaN} values
   *
   * @return Mean score of all test users
   */
  public double getScoreMean() {
    return Maths.arrayAverage(usersScores);
  }

  /**
   * Gets the standard deviation of the test users' scores, ignoring {@code NaN} values
   *
   * @return Standard deviation of all test users' scores
   */
  public double getScoreStandardDeviation() {
    return Maths.arrayStandardDeviation(usersScores);
  }

  /**
   * Gets the 95% confidence interval margin of error (z = 1.96) for the mean score
   *
   * @return 95% confidence interval margin
   */
  public double get95ConfidenceIntervalMargin() {
    return getConfidenceIntervalMargin(1.96);
  }

  /**
   * Gets the 99% confidence interval margin of error (z = 2.58) for the mean score
   *
   * @return 99% confidence interval margin
   */
  public double get99ConfidenceIntervalMargin() {
    return getConfidenceIntervalMargin(2.58);
  }

  /**
   * Computes the confidence interval margin of error for a given critical z-value
   *
   * @param coef Critical z-value corresponding to the desired confidence level
   * @return Confidence interval margin
   */
  private double getConfidenceIntervalMargin(double coef) {
    double mean = this.getScoreMean();
    double standardDeviation = this.getScoreStandardDeviation();
    long sampleSize = Arrays.stream(this.usersScores).filter(score -> !Double.isNaN(score)).count();
    double standardError = standardDeviation / Math.sqrt(sampleSize);
    return coef * standardError;
  }

  /**
   * Exports results of Scorer in CSV format using comma separator and including header
   *
   * @param filename File name
   * @throws IOException When file cannot be created or written
   */
  public void exportResults(String filename) throws IOException {
    exportResults(filename, true);
  }

  /**
   * Exports results of Scorer in CSV format using comma separator
   *
   * @param filename File name
   * @param includeHeader Include CSV header line. By default: true
   * @throws IOException When file cannot be created or written
   */
  public void exportResults(String filename, boolean includeHeader) throws IOException {
    exportResults(filename, ",", includeHeader);
  }

  /**
   * Exports results of Scorer in CSV format including header
   *
   * @param filename File name
   * @param separator CSV separator field. By default: comma character (,)
   * @throws IOException When file cannot be created or written
   */
  public void exportResults(String filename, String separator) throws IOException {
    exportResults(filename, separator, true);
  }

  /**
   * Exports results of Scorer in CSV format
   *
   * @param filename File name
   * @param separator CSV separator field. By default: comma character (,)
   * @param includeHeader Include CSV header line. By default: true
   * @throws IOException When file cannot be created or written
   */
  public void exportResults(String filename, String separator, boolean includeHeader)
          throws IOException {
    File f = new File(filename);
    File parent = f.getAbsoluteFile().getParentFile();
    if (!parent.exists() && !parent.mkdirs()) {
      throw new IOException("Unable to create directory " + parent);
    }

    PrintWriter writer = new PrintWriter(f);

    if (includeHeader) {
      writer.print("testUserIndex");
      writer.print(separator);
      writer.print("userId");
      writer.print(separator);

      String scorerName = this.getClass().getSimpleName();
      writer.print(scorerName);

      writer.println();
    }

    for (int testUserIndex = 0; testUserIndex < usersScores.length; testUserIndex++) {
      writer.print(testUserIndex);
      writer.print(separator);

      TestUser testUser = recommender.getDataModel().getTestUser(testUserIndex);
      String userId = testUser.getId();
      writer.print(userId);
      writer.print(separator);

      writer.print(usersScores[testUserIndex]);

      writer.println();
    }

    writer.close();
  }

  /** Private inner class used to parallelize the computation of the quality measures */
  private class EvaluateUsers implements Partible<TestUser> {

    /** Initializes a fresh array to store each test user's score before parallel execution */
    @Override
    public void beforeRun() {
      usersScores = new double[recommender.getDataModel().getNumberOfTestUsers()];
    }

    /**
     * Evaluates and stores the score for a single test user
     *
     * @param testUser Test user being evaluated
     */
    @Override
    public void run(TestUser testUser) {
      int testUserIndex = testUser.getTestUserIndex();
      usersScores[testUserIndex] = getUserScore(testUser);
    }

    /** No post-processing is needed because {@link #getScore()} computes metrics on demand */
    @Override
    public void afterRun() {}
  }
}