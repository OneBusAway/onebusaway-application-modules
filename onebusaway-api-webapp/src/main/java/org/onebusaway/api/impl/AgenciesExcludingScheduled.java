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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.onebusaway.transit_data.model.AgencyWithCoverageBean;
import org.onebusaway.transit_data.services.TransitDataService;
import org.onebusaway.util.services.configuration.ConfigurationService;

/**
 * The agencies configured with <code>hideScheduleInfo</code>, for which the
 * API shows real-time arrivals only.
 *
 * Working this out takes a remote call for the agency list and a
 * configuration lookup per agency, and arrivals and trip-details requests
 * need it every time, so the answer is kept for a short while.
 */
public class AgenciesExcludingScheduled {

  static final long LIFETIME_NANOS = 30L * 1000 * 1000 * 1000;

  private static final AgenciesExcludingScheduled SHARED = new AgenciesExcludingScheduled();

  private static class Answer {
    final TransitDataService service;
    final ConfigurationService config;
    final long computedAt;
    final Set<String> agencyIds;

    Answer(TransitDataService service, ConfigurationService config, long computedAt, Set<String> agencyIds) {
      this.service = service;
      this.config = config;
      this.computedAt = computedAt;
      this.agencyIds = agencyIds;
    }
  }

  private volatile Answer _answer;

  /** The instance shared by all API actions. */
  public static AgenciesExcludingScheduled shared() {
    return SHARED;
  }

  /**
   * @return a set the caller is free to change
   */
  public HashSet<String> get(TransitDataService service, ConfigurationService config) {
    Answer answer = _answer;
    long now = nanoTime();
    if (answer == null || answer.service != service || answer.config != config
        || now - answer.computedAt > LIFETIME_NANOS) {
      // Requests that arrive together may each compute this once; that is
      // cheaper than making them queue behind a lock.
      answer = new Answer(service, config, now, compute(service, config));
      _answer = answer;
    }
    return new HashSet<String>(answer.agencyIds);
  }

  private static Set<String> compute(TransitDataService service, ConfigurationService config) {
    Set<String> agencyIds = new HashSet<String>();
    List<AgencyWithCoverageBean> allAgencies = service.getAgenciesWithCoverage();
    for (AgencyWithCoverageBean agencyBean : allAgencies) {
      String agency = agencyBean.getAgency().getId();
      if (config.getConfigurationFlagForAgency(agency, "hideScheduleInfo")) {
        agencyIds.add(agency);
      }
    }
    return agencyIds;
  }

  long nanoTime() {
    return System.nanoTime();
  }
}
