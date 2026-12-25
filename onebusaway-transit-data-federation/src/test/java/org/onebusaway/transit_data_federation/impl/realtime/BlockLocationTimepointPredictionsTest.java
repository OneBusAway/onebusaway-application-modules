/**
 * Copyright (C) 2026 Open Transit Software Foundation <info@onebusaway.org>
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.onebusaway.transit_data_federation.impl.realtime;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.onebusaway.transit_data_federation.testing.UnitTestingSupport.aid;
import static org.onebusaway.transit_data_federation.testing.UnitTestingSupport.block;
import static org.onebusaway.transit_data_federation.testing.UnitTestingSupport.linkBlockTrips;
import static org.onebusaway.transit_data_federation.testing.UnitTestingSupport.stopTime;
import static org.onebusaway.transit_data_federation.testing.UnitTestingSupport.trip;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Before;
import org.junit.Test;
import org.onebusaway.gtfs.model.AgencyAndId;
import org.onebusaway.realtime.api.TimepointPredictionRecord;
import org.onebusaway.realtime.api.VehicleLocationRecord;
import org.onebusaway.transit_data_federation.impl.transit_graph.StopEntryImpl;
import org.onebusaway.transit_data_federation.impl.transit_graph.TripEntryImpl;
import org.onebusaway.transit_data_federation.services.blocks.BlockInstance;
import org.onebusaway.transit_data_federation.services.blocks.ScheduledBlockLocation;
import org.onebusaway.transit_data_federation.services.realtime.BlockLocation;
import org.onebusaway.transit_data_federation.services.realtime.ScheduleDeviationSamples;
import org.onebusaway.transit_data_federation.services.realtime.VehicleLocationCacheElement;
import org.onebusaway.transit_data_federation.services.realtime.VehicleLocationCacheElements;
import org.onebusaway.transit_data_federation.services.transit_graph.BlockConfigurationEntry;

/**
 * How {@link AbstractBlockLocationServiceImpl#getBlockLocation} turns a
 * vehicle's timepoint predictions into schedule deviations. Every arrivals
 * request runs this once per vehicle, so the amount of work it does per
 * prediction is pinned here too.
 */
public class BlockLocationTimepointPredictionsTest {

  private static final int TRIPS = 20;

  private static final int STOPS_PER_TRIP = 10;

  private static final long SERVICE_DATE = 1_000_000_000L;

  private static final long TARGET_TIME = SERVICE_DATE + 7_200_000L;

  private final AtomicInteger _stopIdReads = new AtomicInteger();

  private BlockLocationServiceImpl _service;

  private BlockConfigurationEntry _blockConfig;

  private BlockInstance _blockInstance;

  @Before
  public void setup() {
    _service = new BlockLocationServiceImpl();

    List<StopEntryImpl> stops = new ArrayList<StopEntryImpl>();
    for (int s = 0; s < STOPS_PER_TRIP; s++)
      stops.add(new CountingStop(aid("stop" + s)));

    TripEntryImpl[] trips = new TripEntryImpl[TRIPS];
    int id = 0;
    for (int t = 0; t < TRIPS; t++) {
      trips[t] = trip("trip" + t, "serviceId");
      for (int s = 0; s < STOPS_PER_TRIP; s++) {
        int arrival = arrivalTime(t, s);
        stopTime(id++, stops.get(s), trips[t], arrival, arrival + 30, s * 100.0);
      }
    }
    _blockConfig = linkBlockTrips(block("block"), trips);
    _blockInstance = new BlockInstance(_blockConfig, SERVICE_DATE);
    _stopIdReads.set(0);
  }

  @Test
  public void departurePredictionsBecomeDeviationsFromScheduledDeparture() {
    BlockLocation location = locate(
        departure(7, 3, 3, 120), departure(7, 4, 4, 180));

    ScheduleDeviationSamples samples = location.getScheduleDeviations();
    assertArrayEquals(new double[] {arrivalTime(7, 3), arrivalTime(7, 4)},
        samples.getScheduleTimes(), 0.0);
    assertArrayEquals(new double[] {120, 180},
        samples.getScheduleDeviationMus(), 0.0);
  }

  @Test
  public void arrivalOnlyPredictionIsADeviationFromScheduledArrival() {
    TimepointPredictionRecord tpr = prediction(7, 5, 5);
    tpr.setTimepointPredictedArrivalTime(
        SERVICE_DATE + (arrivalTime(7, 5) + 45) * 1000L);

    ScheduleDeviationSamples samples = locate(tpr).getScheduleDeviations();
    assertArrayEquals(new double[] {arrivalTime(7, 5)},
        samples.getScheduleTimes(), 0.0);
    assertArrayEquals(new double[] {45}, samples.getScheduleDeviationMus(),
        0.0);
  }

  @Test
  public void predictionWithoutAStopSequenceMatchesOnStopAndTrip() {
    BlockLocation location = locate(departure(7, 4, -1, 60));

    ScheduleDeviationSamples samples = location.getScheduleDeviations();
    assertArrayEquals(new double[] {arrivalTime(7, 4)},
        samples.getScheduleTimes(), 0.0);
    assertArrayEquals(new double[] {60}, samples.getScheduleDeviationMus(),
        0.0);
  }

  @Test
  public void predictionsForSeveralTripsOfTheBlockAllApply() {
    BlockLocation location = locate(departure(7, 9, 9, 30),
        departure(8, 0, 0, 90), departure(8, 1, 1, 150));

    ScheduleDeviationSamples samples = location.getScheduleDeviations();
    assertArrayEquals(
        new double[] {arrivalTime(7, 9), arrivalTime(8, 0), arrivalTime(8, 1)},
        samples.getScheduleTimes(), 0.0);
    assertArrayEquals(new double[] {30, 90, 150},
        samples.getScheduleDeviationMus(), 0.0);
  }

  @Test
  public void predictionsThatMatchNothingInTheBlockAreIgnored() {
    TimepointPredictionRecord otherTrip = departure(7, 3, 3, 120);
    otherTrip.setTripId(aid("not-in-this-block"));
    TimepointPredictionRecord wrongSequence = departure(7, 3, 8, 120);
    TimepointPredictionRecord noTrip = departure(7, 3, 3, 120);
    noTrip.setTripId(null);

    ScheduleDeviationSamples samples = locate(otherTrip, wrongSequence,
        noTrip).getScheduleDeviations();
    assertTrue(samples.isEmpty());
  }

  /**
   * A prediction names its trip, so only that trip's stop times can match it.
   * Scanning the whole block for every prediction made this the largest CPU
   * cost on the arrivals path: 20 trips x 10 stops here, hundreds of stop
   * times on a real block.
   */
  @Test
  public void workPerPredictionIsBoundedByItsTripNotByTheBlock() {
    TimepointPredictionRecord[] predictions = new TimepointPredictionRecord[6];
    for (int i = 0; i < predictions.length; i++)
      predictions[i] = departure(7, 2 + i, 2 + i, 60);

    BlockLocation location = locate(predictions);

    assertTrue(!location.getScheduleDeviations().isEmpty());
    int limit = predictions.length * STOPS_PER_TRIP * 2;
    assertTrue("read " + _stopIdReads.get() + " stop ids for "
        + predictions.length + " predictions on a " + STOPS_PER_TRIP
        + "-stop trip; expected at most " + limit, _stopIdReads.get() <= limit);
  }

  private BlockLocation locate(TimepointPredictionRecord... predictions) {
    VehicleLocationRecord record = new VehicleLocationRecord();
    record.setVehicleId(aid("vehicle"));
    record.setTimeOfRecord(TARGET_TIME);
    record.setTimepointPredictions(java.util.Arrays.asList(predictions));

    ScheduledBlockLocation scheduled = new ScheduledBlockLocation();
    scheduled.setActiveTrip(_blockConfig.getTrips().get(7));

    VehicleLocationCacheElements elements = new VehicleLocationCacheElements(
        _blockInstance, new VehicleLocationCacheElement(record, scheduled, null));

    _stopIdReads.set(0);
    BlockLocation location = _service.getBlockLocation(_blockInstance,
        elements, scheduled, TARGET_TIME);
    assertNotNull(location);
    return location;
  }

  /** A prediction that the vehicle leaves the stop {@code delay} seconds late. */
  private static TimepointPredictionRecord departure(int tripIndex,
      int stopIndex, int stopSequence, int delay) {
    TimepointPredictionRecord tpr = prediction(tripIndex, stopIndex,
        stopSequence);
    tpr.setTimepointPredictedDepartureTime(
        SERVICE_DATE + (arrivalTime(tripIndex, stopIndex) + 30 + delay) * 1000L);
    return tpr;
  }

  private static TimepointPredictionRecord prediction(int tripIndex,
      int stopIndex, int stopSequence) {
    TimepointPredictionRecord tpr = new TimepointPredictionRecord();
    tpr.setTripId(aid("trip" + tripIndex));
    tpr.setTimepointId(aid("stop" + stopIndex));
    tpr.setStopSequence(stopSequence);
    return tpr;
  }

  private static int arrivalTime(int tripIndex, int stopIndex) {
    return tripIndex * 3600 + stopIndex * 120;
  }

  private class CountingStop extends StopEntryImpl {

    private static final long serialVersionUID = 1L;

    CountingStop(AgencyAndId id) {
      super(id, 47.6, -122.3);
    }

    @Override
    public AgencyAndId getId() {
      _stopIdReads.incrementAndGet();
      return super.getId();
    }
  }
}
