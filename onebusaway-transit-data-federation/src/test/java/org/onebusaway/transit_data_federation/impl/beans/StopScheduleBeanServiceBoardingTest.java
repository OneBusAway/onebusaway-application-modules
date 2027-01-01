/**
 * Copyright (C) 2027 OneBusAway contributors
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
package org.onebusaway.transit_data_federation.impl.beans;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.onebusaway.transit_data_federation.testing.UnitTestingSupport.*;

import java.util.Collections;
import java.util.List;

import org.junit.Test;
import org.onebusaway.gtfs.model.calendar.ServiceDate;
import org.onebusaway.gtfs.model.calendar.ServiceInterval;
import org.onebusaway.transit_data.model.StopRouteDirectionScheduleBean;
import org.onebusaway.transit_data.model.StopTimeInstanceBean;
import org.onebusaway.transit_data.model.schedule.FrequencyInstanceBean;
import org.onebusaway.transit_data_federation.impl.transit_graph.StopEntryImpl;
import org.onebusaway.transit_data_federation.impl.transit_graph.StopTimeEntryImpl;
import org.onebusaway.transit_data_federation.impl.transit_graph.TripEntryImpl;
import org.onebusaway.transit_data_federation.model.narrative.TripNarrative;
import org.onebusaway.transit_data_federation.services.ExtendedCalendarService;
import org.onebusaway.transit_data_federation.services.beans.RouteBeanService;
import org.onebusaway.transit_data_federation.services.blocks.BlockIndexService;
import org.onebusaway.transit_data_federation.services.blocks.BlockStopTimeIndex;
import org.onebusaway.transit_data_federation.services.blocks.FrequencyBlockStopTimeIndex;
import org.onebusaway.transit_data_federation.services.narrative.NarrativeService;
import org.onebusaway.transit_data_federation.services.transit_graph.BlockConfigurationEntry;
import org.onebusaway.transit_data_federation.services.transit_graph.ServiceIdActivation;
import org.onebusaway.transit_data_federation.services.transit_graph.TransitGraphDao;

public class StopScheduleBeanServiceBoardingTest {

  @Test
  public void noPickupDisablesOnlyDeparture() {
    assertFlags(schedule(1, 1, 0), true, false);
  }

  @Test
  public void noDropOffDisablesOnlyArrival() {
    assertFlags(schedule(1, 0, 1), false, true);
  }

  @Test
  public void conditionalServiceRemainsEnabled() {
    assertFlags(schedule(1, 2, 3), true, true);
    assertFlags(schedule(1, 3, 2), true, true);
  }

  @Test
  public void blockBoundariesStillApply() {
    assertFlags(schedule(0, 0, 0), false, true);
    assertFlags(schedule(2, 0, 0), true, false);
  }

  private void assertFlags(StopRouteDirectionScheduleBean direction,
      boolean arrival, boolean departure) {
    FrequencyInstanceBean frequency = direction.getFrequencies().get(0);
    assertEquals(arrival, frequency.isArrivalEnabled());
    assertEquals(departure, frequency.isDepartureEnabled());

    StopTimeInstanceBean scheduled = direction.getStopTimes().get(0);
    assertEquals(arrival, scheduled.isArrivalEnabled());
    assertEquals(departure, scheduled.isDepartureEnabled());
  }

  private StopRouteDirectionScheduleBean schedule(int position, int pickup,
      int dropOff) {
    TripEntryImpl trip = trip("T", "S", 2000).setRoute(route("R"));
    routeCollection("R", trip.getRoute());
    StopEntryImpl[] stops = {stop("A"), stop("B"), stop("C")};
    for (int i = 0; i < stops.length; i++) {
      StopTimeEntryImpl time = stopTime(i, stops[i], trip, i * 300, i * 1000);
      if (i == position) {
        time.setPickupType(pickup);
        time.setDropOffType(dropOff);
      }
    }

    StopEntryImpl stop = stops[position];
    TransitGraphDao graph = mock(TransitGraphDao.class);
    when(graph.getStopEntryForId(stop.getId())).thenReturn(stop);

    ServiceDate date = new ServiceDate(2026, 1, 5);
    ServiceIdActivation ids = serviceIds("S");
    ExtendedCalendarService calendar = mock(ExtendedCalendarService.class);
    when(calendar.getServiceDatesForServiceIds(ids)).thenReturn(
        Collections.singleton(date));

    List<BlockConfigurationEntry> blocks = Collections.singletonList(
        blockConfiguration(block("block"), ids, trip));
    ServiceInterval interval = new ServiceInterval(0, 0, 3600, 3600);
    int[] indices = {position};
    BlockIndexService index = mock(BlockIndexService.class);
    when(index.getStopTimeIndicesForStop(stop)).thenReturn(Collections.singletonList(
        new BlockStopTimeIndex(blocks, indices, interval)));
    when(index.getFrequencyStopTimeIndicesForStop(stop)).thenReturn(
        Collections.singletonList(new FrequencyBlockStopTimeIndex(
            Collections.singletonList(frequency(0, 3600, 600, 0)), blocks,
            indices, interval)));

    NarrativeService narrative = mock(NarrativeService.class);
    when(narrative.getTripForId(trip.getId())).thenReturn(
        TripNarrative.builder().setTripHeadsign("Central").create());

    StopScheduleBeanServiceImpl service = new StopScheduleBeanServiceImpl();
    service.setTransitGraphDao(graph);
    service.setCalendarService(calendar);
    service.setBlockIndexService(index);
    service.setRouteBeanService(mock(RouteBeanService.class));
    service.setNarrativeService(narrative);
    return service.getScheduledArrivalsForStopAndDate(stop.getId(), date)
        .get(0).getDirections().get(0);
  }
}
