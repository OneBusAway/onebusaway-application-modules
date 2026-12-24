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
package org.onebusaway.users.impl;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.Before;
import org.junit.Test;
import org.onebusaway.users.services.ApiKeyPermissionService.Status;
import org.onebusaway.users.services.UserService;
import org.onebusaway.util.SystemTime;

public class ApiKeyPermissionServiceImplTest {

  private static final long ONE_HOUR = 60 * 60 * 1000L;

  private ApiKeyPermissionServiceImpl _service;

  @Before
  public void setup() {
    UserService userService = mock(UserService.class);
    when(userService.getMinApiRequestIntervalForKey(anyString(), anyBoolean())).thenReturn(ONE_HOUR);
    when(userService.getMinApiRequestIntervalForKey(eq("unknown"), anyBoolean())).thenReturn(null);
    when(userService.getMinApiRequestIntervalForKey(eq("unlimited"), anyBoolean())).thenReturn(0L);
    _service = new ApiKeyPermissionServiceImpl();
    _service.setUserService(userService);
  }

  @Test
  public void unknownKeysAreUnauthorized() {
    assertEquals(Status.UNAUTHORIZED, _service.getPermission("unknown", "api"));
  }

  @Test
  public void aSecondRequestInsideTheIntervalIsRateLimited() {
    assertEquals(Status.AUTHORIZED, _service.getPermission("key", "api"));
    assertEquals(Status.RATE_EXCEEDED, _service.getPermission("key", "api"));
  }

  @Test
  public void aKeyWithNoMinimumIntervalIsNeverRateLimited() {
    for (int i = 0; i < 100; i++)
      assertEquals(Status.AUTHORIZED, _service.getPermission("unlimited", "api"));
  }

  /**
   * Two requests with the same key can record their visits in the opposite
   * order to the one they read the clock in. A key with no limit must not be
   * refused because the visit before it carries a slightly later time.
   */
  @Test
  public void aKeyWithNoMinimumIntervalIsNotLimitedByALaterVisit() {
    long adjustment = SystemTime.getAdjustment();
    try {
      SystemTime.setAdjustment(adjustment + ONE_HOUR);
      assertEquals(Status.AUTHORIZED, _service.getPermission("unlimited", "api"));
      SystemTime.setAdjustment(adjustment);
      assertEquals(Status.AUTHORIZED, _service.getPermission("unlimited", "api"));
    } finally {
      SystemTime.setAdjustment(adjustment);
    }
  }

  /**
   * Every request thread records its visit in the same map. With an
   * unsynchronized HashMap, concurrent first visits lose each other's entries
   * (or corrupt the table), so some keys are not limited at all.
   */
  @Test
  public void visitsRecordedConcurrentlyAreAllRemembered() throws Exception {
    final int threads = 8;
    final int keysPerThread = 20000;
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    try {
      final CyclicBarrier start = new CyclicBarrier(threads);
      List<Future<Void>> visits = new ArrayList<Future<Void>>();
      for (int t = 0; t < threads; t++) {
        final int thread = t;
        visits.add(pool.submit(new Callable<Void>() {
          @Override
          public Void call() throws Exception {
            start.await();
            for (int k = 0; k < keysPerThread; k++)
              _service.getPermission("key-" + thread + "-" + k, "api");
            return null;
          }
        }));
      }
      for (Future<Void> visit : visits)
        visit.get();
    } finally {
      pool.shutdownNow();
    }

    int forgotten = 0;
    for (int t = 0; t < threads; t++) {
      for (int k = 0; k < keysPerThread; k++) {
        if (_service.getPermission("key-" + t + "-" + k, "api") != Status.RATE_EXCEEDED)
          forgotten++;
      }
    }
    assertEquals("keys whose first visit was lost", 0, forgotten);
  }
}
