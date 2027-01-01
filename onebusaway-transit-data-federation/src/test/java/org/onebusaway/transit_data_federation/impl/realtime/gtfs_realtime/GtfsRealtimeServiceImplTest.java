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
package org.onebusaway.transit_data_federation.impl.realtime.gtfs_realtime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;

import org.junit.Test;
import org.onebusaway.alerts.impl.ServiceAlertRecord;
import org.onebusaway.alerts.impl.ServiceAlertTimeRange;
import org.onebusaway.alerts.service.ServiceAlertsService;

import com.google.transit.realtime.GtfsRealtime.TimeRange;

public class GtfsRealtimeServiceImplTest {

  @Test
  public void activePeriodUsesEpochSeconds() {
    TimeRange period = exportPeriod(1_700_000_000_123L, 1_700_003_600_999L);

    assertEquals(1_700_000_000L, period.getStart());
    assertEquals(1_700_003_600L, period.getEnd());
  }

  @Test
  public void openEndedPeriodsKeepMissingBoundsUnset() {
    TimeRange startOnly = exportPeriod(1_700_000_000_000L, null);
    assertEquals(1_700_000_000L, startOnly.getStart());
    assertFalse(startOnly.hasEnd());

    TimeRange endOnly = exportPeriod(null, 1_700_003_600_000L);
    assertFalse(endOnly.hasStart());
    assertEquals(1_700_003_600L, endOnly.getEnd());
  }

  private TimeRange exportPeriod(Long from, Long to) {
    ServiceAlertTimeRange window = new ServiceAlertTimeRange();
    window.setFromValue(from);
    window.setToValue(to);

    ServiceAlertRecord alert = new ServiceAlertRecord();
    alert.setAgencyId("agency");
    alert.setServiceAlertId("alert");
    alert.getActiveWindows().add(window);

    ServiceAlertsService alerts = mock(ServiceAlertsService.class);
    when(alerts.getAllServiceAlerts()).thenReturn(Collections.singletonList(alert));
    GtfsRealtimeServiceImpl service = new GtfsRealtimeServiceImpl();
    service.setServiceAlertsService(alerts);
    return service.getAlerts().getEntity(0).getAlert().getActivePeriod(0);
  }
}
