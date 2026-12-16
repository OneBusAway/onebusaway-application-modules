/**
 * Copyright (C) 2011 Google, Inc.
 * Copyright (C) 2015 University of South Florida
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
package org.onebusaway.transit_data_federation.impl.realtime.gtfs_realtime;

import com.google.transit.realtime.GtfsRealtime.TimeRange;
import org.junit.Test;
import org.onebusaway.alerts.impl.ServiceAlertRecord;
import org.onebusaway.alerts.impl.ServiceAlertTimeRange;
import org.onebusaway.alerts.service.ServiceAlertsService;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class GtfsRealtimeServiceImplTest {

  @Test
  public void testAlertActivePeriodUsesEpochSeconds() {
    TimeRange period = exportPeriod(1700000000123L, 1700000060987L);

    assertEquals(1700000000L, period.getStart());
    assertEquals(1700000060L, period.getEnd());
  }

  @Test
  public void testAlertActivePeriodPreservesMissingEndpoints() {
    TimeRange startOnly = exportPeriod(1700000000123L, null);
    assertEquals(1700000000L, startOnly.getStart());
    assertFalse(startOnly.hasEnd());

    TimeRange endOnly = exportPeriod(null, 1700000060987L);
    assertFalse(endOnly.hasStart());
    assertEquals(1700000060L, endOnly.getEnd());
  }

  private TimeRange exportPeriod(Long startMillis, Long endMillis) {
    ServiceAlertTimeRange range = new ServiceAlertTimeRange();
    range.setFromValue(startMillis);
    range.setToValue(endMillis);

    ServiceAlertRecord alert = new ServiceAlertRecord();
    alert.setAgencyId("1");
    alert.setServiceAlertId("alert");
    alert.setActiveWindows(Collections.singleton(range));
    alert.setAllAffects(Collections.emptySet());

    ServiceAlertsService alerts = mock(ServiceAlertsService.class);
    when(alerts.getAllServiceAlerts()).thenReturn(List.of(alert));
    GtfsRealtimeServiceImpl service = new GtfsRealtimeServiceImpl();
    service.setServiceAlertsService(alerts);

    return service.getAlerts().getEntity(0).getAlert().getActivePeriod(0);
  }
}
