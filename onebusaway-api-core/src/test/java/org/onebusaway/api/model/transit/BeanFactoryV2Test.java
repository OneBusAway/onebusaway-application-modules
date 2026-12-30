/**
 * Copyright (C) 2026 OneBusAway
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
package org.onebusaway.api.model.transit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.Date;

import org.junit.Test;
import org.onebusaway.transit_data.model.AgencyBean;
import org.onebusaway.transit_data.model.RouteBean;
import org.onebusaway.transit_data.model.StopBean;
import org.onebusaway.transit_data.model.StopRouteScheduleBean;
import org.onebusaway.transit_data.model.StopScheduleBean;
import org.onebusaway.transit_data.model.trips.TripBean;

public class BeanFactoryV2Test {

  /**
   * A {@link StopBean} can carry a null {@link RouteBean} in its routes list
   * when the bundle's stop->route-collection index references a collection that
   * no longer resolves (the production trigger for issue #461). The serializer
   * must skip it rather than NPE, which would otherwise unwind out of the action
   * and emit a bare "null" response body.
   */
  @Test
  public void getStopSkipsNullRoute() {
    BeanFactoryV2 factory = new BeanFactoryV2(true);

    StopBean stop = new StopBean();
    stop.setId("1_stop");
    stop.setRoutes(Collections.singletonList((RouteBean) null));

    StopV2Bean bean = factory.getStop(stop);

    assertTrue(bean.getRouteIds().isEmpty());
  }

  @Test
  public void getStopScheduleAddsTripReferences() {
    BeanFactoryV2 factory = new BeanFactoryV2(true);

    AgencyBean agency = new AgencyBean();
    agency.setId("1");
    agency.setName("Metro");

    RouteBean.Builder routeBuilder = RouteBean.builder();
    routeBuilder.setId("1_route");
    routeBuilder.setAgency(agency);
    routeBuilder.setShortName("10");
    RouteBean route = routeBuilder.create();

    TripBean trip = new TripBean();
    trip.setId("1_trip");
    trip.setRoute(route);
    trip.setDirectionId("0");
    trip.setServiceId("1_weekday");
    trip.setTripHeadsign("Downtown");
    trip.setRouteShortName("10");

    StopRouteScheduleBean routeSchedule = new StopRouteScheduleBean();
    routeSchedule.setRoute(route);
    routeSchedule.getTrips().add(trip);

    StopBean stop = new StopBean();
    stop.setId("1_stop");
    stop.setRoutes(Collections.emptyList());

    StopScheduleBean schedule = new StopScheduleBean();
    schedule.setDate(new Date(0));
    schedule.setStop(stop);
    schedule.setRoutes(Collections.singletonList(routeSchedule));

    EntryWithReferencesBean<StopScheduleV2Bean> response = factory.getResponse(schedule);

    assertNotNull(response.getReferences().getTrips());
    assertEquals(1, response.getReferences().getTrips().size());
    TripV2Bean tripReference = response.getReferences().getTrips().get(0);
    assertEquals("1_trip", tripReference.getId());
    assertEquals("1_route", tripReference.getRouteId());
    assertEquals("Downtown", tripReference.getTripHeadsign());
  }

  @Test
  public void getStopScheduleHandlesMissingTripsFromCachedEntry() {
    BeanFactoryV2 factory = new BeanFactoryV2(true);

    AgencyBean agency = new AgencyBean();
    agency.setId("1");
    agency.setName("Metro");

    RouteBean.Builder routeBuilder = RouteBean.builder();
    routeBuilder.setId("1_route");
    routeBuilder.setAgency(agency);
    routeBuilder.setShortName("10");
    RouteBean route = routeBuilder.create();

    StopRouteScheduleBean routeSchedule = new StopRouteScheduleBean();
    routeSchedule.setRoute(route);
    routeSchedule.setTrips(null);

    StopBean stop = new StopBean();
    stop.setId("1_stop");
    stop.setRoutes(Collections.emptyList());

    StopScheduleBean schedule = new StopScheduleBean();
    schedule.setDate(new Date(0));
    schedule.setStop(stop);
    schedule.setRoutes(Collections.singletonList(routeSchedule));

    EntryWithReferencesBean<StopScheduleV2Bean> response = factory.getResponse(schedule);
    assertNotNull(response);
    assertEquals(1, response.getEntry().getStopRouteSchedules().size());
    assertTrue(response.getReferences().getTrips() == null
        || response.getReferences().getTrips().isEmpty());

    BeanFactoryV2 withoutReferences = new BeanFactoryV2(false);
    assertNotNull(withoutReferences.getResponse(schedule));
  }
}
