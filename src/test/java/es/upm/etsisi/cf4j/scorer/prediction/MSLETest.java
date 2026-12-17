package es.upm.etsisi.cf4j.scorer.prediction;

import es.upm.etsisi.cf4j.data.*;
import es.upm.etsisi.cf4j.data.types.DataSetEntry;
import es.upm.etsisi.cf4j.recommender.Recommender;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MSLETest {

  private static DataModel datamodel;

  @BeforeAll
  static void initAll() {
      List<DataSetEntry> entries = new ArrayList<>();
      entries.add(new DataSetEntry("u0", "i0", 2.0));
      entries.add(new DataSetEntry("u0", "i1", 3.0));
      entries.add(new DataSetEntry("u0", "i2", 1.0));
      entries.add(new DataSetEntry("u0", "i3", 5.0));
      entries.add(new DataSetEntry("u0", "i4", 4.0));
      entries.add(new DataSetEntry("u0", "i5", 3.0));
      DataSet dataset = new ManualDataSet(entries, 0.0, 42L);
      datamodel = new DataModel(dataset);
  }

  @Test
  void getPerfectScore() {
      Map<String, Double> perfectPrediction = Map.of("i0", 2.0,
              "i1", 3.0,
              "i2", 1.0,
              "i3", 5.0,
              "i4", 4.0,
              "i5", 3.0);;

      MeanSquaredLogError metric = new MeanSquaredLogError(new DummyRecommender(datamodel, perfectPrediction)); // Recommender not needed;
      metric.fit();
      assertEquals(0.0, metric.getScore());
    }

    @Test
    void getSlightlyPerfectScore() {
    Map<String, Double> perfectPrediction = Map.of("i0", 2.0,
            "i1", 2.0,
            "i2", 1.0,
            "i3", 4.0,
            "i4", 4.0,
            "i5", 3.0);;

    MeanSquaredLogError metric = new MeanSquaredLogError(new DummyRecommender(datamodel, perfectPrediction)); // Recommender not needed;
    metric.fit();
    assertEquals(0.019333687480320504, metric.getScore());
}

@Test
void getMinimumPredictionScore() {
    Map<String, Double> perfectPrediction = Map.of("i0", 1.0,
            "i1", 1.0,
            "i2", 1.0,
            "i3", 1.0,
            "i4", 1.0,
            "i5", 1.0);;

    MeanSquaredLogError metric = new MeanSquaredLogError(new DummyRecommender(datamodel, perfectPrediction)); // Recommender not needed;
    metric.fit();
    assertEquals(0.5286409413101041, metric.getScore());
}

@Test
void getMaximumPredictionScore() {
    Map<String, Double> perfectPrediction = Map.of("i0", 5.0,
            "i1", 5.0,
            "i2", 5.0,
            "i3", 5.0,
            "i4", 5.0,
            "i5", 5.0);;

    MeanSquaredLogError metric = new MeanSquaredLogError(new DummyRecommender(datamodel, perfectPrediction)); // Recommender not needed;
    metric.fit();
    assertEquals(0.3415745054314809, metric.getScore());
}

  private class DummyRecommender extends Recommender {

      private Map<String, Double> predictions;

      public DummyRecommender(DataModel datamodel, Map<String, Double> predictions) {
          super(datamodel);
          this.predictions = predictions;
      }

      @Override
      public void fit() {

      }

      @Override
      public double predict(int userIndex, int itemIndex) {
          Item item = datamodel.getItem(itemIndex);
          String itemId = item.getId();
          return predictions.getOrDefault(itemId, Double.NaN);
      }
  }
}
