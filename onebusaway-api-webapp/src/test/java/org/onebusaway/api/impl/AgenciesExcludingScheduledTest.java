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
package org.onebusaway.api.impl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Before;
import org.junit.Test;
import org.onebusaway.transit_data.model.AgencyBean;
import org.onebusaway.transit_data.model.AgencyWithCoverageBean;
import org.onebusaway.transit_data.services.TransitDataService;
import org.onebusaway.util.services.configuration.ConfigurationService;

public class AgenciesExcludingScheduledTest {

  private TransitDataService _service;
  private ConfigurationService _config;
  private long _now = 5000000L;

  private final AgenciesExcludingScheduled _agencies = new AgenciesExcludingScheduled() {
    @Override
    long nanoTime() {
      return _now;
    }
  };

  @Before
  public void setup() {
    _service = mock(TransitDataService.class);
    _config = mock(ConfigurationService.class);
    when(_service.getAgenciesWithCoverage()).thenReturn(agencies("1", "40", "95"));
    when(_config.getConfigurationFlagForAgency(anyString(), eq("hideScheduleInfo"))).thenReturn(false);
    when(_config.getConfigurationFlagForAgency("40", "hideScheduleInfo")).thenReturn(true);
  }

  @Test
  public void agenciesFlaggedToHideScheduleInfoAreReturned() {
    assertEquals(Collections.singleton("40"), _agencies.get(_service, _config));
  }

  /**
   * Arrivals and trip-details requests ask this on every request. It used to
   * cost each of them a remote call for the agency list plus a configuration
   * lookup per agency, for an answer that changes only with the bundle or the
   * configuration.
   */
  @Test
  public void theAgencyListIsNotFetchedForEveryRequest() {
    for (int i = 0; i < 100; i++)
      assertEquals(Collections.singleton("40"), _agencies.get(_service, _config));
    verify(_service, times(1)).getAgenciesWithCoverage();
  }

  @Test
  public void theAnswerIsRefreshedAfterItsLifetime() {
    _agencies.get(_service, _config);
    when(_config.getConfigurationFlagForAgency("95", "hideScheduleInfo")).thenReturn(true);

    _now += AgenciesExcludingScheduled.LIFETIME_NANOS + 1;

    Set<String> expected = new HashSet<String>();
    expected.add("40");
    expected.add("95");
    assertEquals(expected, _agencies.get(_service, _config));
    verify(_service, times(2)).getAgenciesWithCoverage();
  }

  @Test
  public void callersGetTheirOwnCopy() {
    _agencies.get(_service, _config).add("1");
    assertEquals(Collections.singleton("40"), _agencies.get(_service, _config));
  }

  @Test
  public void aDifferentServiceIsAskedAgain() {
    _agencies.get(_service, _config);
    TransitDataService other = mock(TransitDataService.class);
    when(other.getAgenciesWithCoverage()).thenReturn(agencies("7"));
    assertTrue(_agencies.get(other, _config).isEmpty());
    verify(other, times(1)).getAgenciesWithCoverage();
  }

  private static List<AgencyWithCoverageBean> agencies(String... ids) {
    List<AgencyWithCoverageBean> beans = new ArrayList<AgencyWithCoverageBean>();
    for (String id : ids) {
      AgencyBean agency = new AgencyBean();
      agency.setId(id);
      AgencyWithCoverageBean bean = new AgencyWithCoverageBean();
      bean.setAgency(agency);
      beans.add(bean);
    }
    return beans;
  }
}
