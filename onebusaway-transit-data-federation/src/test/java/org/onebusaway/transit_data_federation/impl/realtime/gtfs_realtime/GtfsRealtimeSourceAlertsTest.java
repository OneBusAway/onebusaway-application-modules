/**
 * Copyright (C) 2026 Open Transit Software Foundation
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
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.ArgumentCaptor;
import org.onebusaway.alerts.impl.ServiceAlertRecord;
import org.onebusaway.alerts.service.ServiceAlerts;
import org.onebusaway.alerts.service.ServiceAlertsService;
import org.onebusaway.gtfs.model.AgencyAndId;

import com.google.transit.realtime.GtfsRealtime.Alert;
import com.google.transit.realtime.GtfsRealtime.EntitySelector;
import com.google.transit.realtime.GtfsRealtime.FeedEntity;
import com.google.transit.realtime.GtfsRealtime.FeedHeader;
import com.google.transit.realtime.GtfsRealtime.FeedMessage;
import com.google.transit.realtime.GtfsRealtime.TranslatedString;
import com.google.transit.realtime.GtfsRealtime.TranslatedString.Translation;

/**
 * Alerts feeds are polled every refresh interval and usually return the same
 * alerts. Each save is a database round trip, so unchanged alerts must not be
 * saved again.
 */
public class GtfsRealtimeSourceAlertsTest {

  @Rule
  public TemporaryFolder _folder = new TemporaryFolder();

  private GtfsRealtimeSource _source;
  private ServiceAlertsService _alertsService;

  @Before
  public void setup() throws Exception {
    _alertsService = mock(ServiceAlertsService.class);
    when(_alertsService.getAllServiceAlerts()).thenReturn(Collections.<ServiceAlertRecord>emptyList());
    // the service holds every saved alert unless a test says otherwise
    when(_alertsService.getServiceAlertForId(any(AgencyAndId.class))).thenReturn(new ServiceAlertRecord());

    _source = new GtfsRealtimeSource();
    _source.setAgencyIds(Collections.singletonList("1"));
    _source.setFeedId("feed");
    _source.setAlertsUrl(new URL("http://localhost/alerts.pb"));
    _source.setAlertCollectionUrl(new URL("http://localhost/alert-collection.pb"));
    _source.setServiceAlertService(_alertsService);
    _source.setAlertLibrary(new GtfsRealtimeAlertLibrary());
  }

  @Test
  public void unchangedAlertsAreNotSavedAgain() throws Exception {
    _source.handleAlerts(feed("Detour on route 10"));
    Thread.sleep(5); // conversion stamps the current time; make sure it moves
    _source.handleAlerts(feed("Detour on route 10"));

    assertEquals(1, savedAlertCount());
  }

  @Test
  public void changedAlertsAreSavedAgain() throws Exception {
    _source.handleAlerts(feed("Detour on route 10"));
    Thread.sleep(5);
    _source.handleAlerts(feed("Detour on route 10 has ended"));

    assertEquals(2, savedAlertCount());
  }

  @Test
  public void unchangedAlertsTheServiceLostAreSavedAgain() throws Exception {
    _source.handleAlerts(feed("Detour on route 10"));
    // e.g. pruned when a poll omitted it, or deleted from the admin console
    when(_alertsService.getServiceAlertForId(any(AgencyAndId.class))).thenReturn(null);
    _source.handleAlerts(feed("Detour on route 10"));

    assertEquals(2, savedAlertCount());
  }

  @Test
  public void changedAlertsWhoseSaveFailedAreSavedAgain() throws Exception {
    _source.handleAlerts(feed("Detour on route 10"));
    // fail the update itself, not the empty batch of new alerts saved before it
    when(_alertsService.createOrUpdateServiceAlerts(anyString(),
        argThat((List<ServiceAlertRecord> l) -> l != null && !l.isEmpty())))
        .thenThrow(new RuntimeException("database unavailable"))
        .thenReturn(Collections.<ServiceAlertRecord>emptyList());
    try {
      _source.handleAlerts(feed("Detour on route 10 has ended"));
      fail("expected the save to fail");
    } catch (RuntimeException expected) {
    }
    // the service still holds the alert, so only the content check can retry it
    _source.handleAlerts(feed("Detour on route 10 has ended"));

    // the first poll's save, the failed attempt, and the retry
    assertEquals(3, savedAlertCount());
  }

  @Test
  public void unchangedCollectionAlertsAreNotSavedAgain() throws Exception {
    _source.handleAlertCollection(collection("Detour on route 10", 1000L));
    _source.handleAlertCollection(collection("Detour on route 10", 1000L));

    assertEquals(1, savedAlertCount());
  }

  @Test
  public void collectionAlertsWithNewTimestampsAreSavedAgain() throws Exception {
    // unlike the GTFS-RT converter, a collection's publisher sets these times
    _source.handleAlertCollection(collection("Detour on route 10", 1000L));
    _source.handleAlertCollection(collection("Detour on route 10", 2000L));

    assertEquals(2, savedAlertCount());
  }

  /** One failed poll must not remove every alert the feed has published. */
  @Test
  public void aFailedCollectionFetchKeepsTheAlerts() throws Exception {
    theServiceHoldsAnAlertFromThisFeed();
    URL unreachable = new File(_folder.getRoot(), "missing.pb").toURI().toURL();

    _source.handleAlertCollection(_source.readAlertCollectionFromUrl(unreachable));

    verify(_alertsService, never()).removeServiceAlerts(any());
  }

  @Test
  public void anEmptyCollectionRemovesTheAlerts() throws Exception {
    theServiceHoldsAnAlertFromThisFeed();
    // a collection with no alerts serializes to no bytes
    URL empty = _folder.newFile("empty.pb").toURI().toURL();

    _source.handleAlertCollection(_source.readAlertCollectionFromUrl(empty));

    verify(_alertsService).removeServiceAlerts(
        Collections.singletonList(new AgencyAndId("1", "C1")));
  }

  private void theServiceHoldsAnAlertFromThisFeed() {
    ServiceAlertRecord held = new ServiceAlertRecord();
    held.setAgencyId("1");
    held.setServiceAlertId("C1");
    held.setSource("feed");
    when(_alertsService.getAllServiceAlerts()).thenReturn(Collections.singletonList(held));
  }

  private int savedAlertCount() {
    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<ServiceAlertRecord>> saved = ArgumentCaptor.forClass((Class) List.class);
    verify(_alertsService, atLeastOnce()).createOrUpdateServiceAlerts(anyString(), saved.capture());
    List<ServiceAlertRecord> all = new ArrayList<>();
    for (List<ServiceAlertRecord> batch : saved.getAllValues()) all.addAll(batch);
    return all.size();
  }

  private static ServiceAlerts.ServiceAlertsCollection collection(String summary, long time) {
    ServiceAlerts.ServiceAlert alert = ServiceAlerts.ServiceAlert.newBuilder()
        .setId(ServiceAlerts.Id.newBuilder().setAgencyId("1").setId("C1"))
        .setCreationTime(time)
        .setModifiedTime(time)
        .setSummary(ServiceAlerts.TranslatedString.newBuilder()
            .addTranslation(ServiceAlerts.TranslatedString.Translation.newBuilder()
                .setText(summary).setLanguage("en")))
        .build();
    return ServiceAlerts.ServiceAlertsCollection.newBuilder().addServiceAlerts(alert).build();
  }

  private static FeedMessage feed(String header) {
    Alert alert = Alert.newBuilder()
        .addInformedEntity(EntitySelector.newBuilder().setAgencyId("1"))
        .setHeaderText(TranslatedString.newBuilder()
            .addTranslation(Translation.newBuilder().setText(header).setLanguage("en")))
        .build();
    return FeedMessage.newBuilder()
        .setHeader(FeedHeader.newBuilder().setGtfsRealtimeVersion("2.0").setTimestamp(1700000000L))
        .addEntity(FeedEntity.newBuilder().setId("A1").setAlert(alert))
        .build();
  }
}
