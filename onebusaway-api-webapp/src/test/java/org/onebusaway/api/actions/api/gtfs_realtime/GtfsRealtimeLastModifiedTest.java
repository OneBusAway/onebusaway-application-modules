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
package org.onebusaway.api.actions.api.gtfs_realtime;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.Test;

public class GtfsRealtimeLastModifiedTest {

  /**
   * The actions pass the feed time in milliseconds. It used to be multiplied
   * by 1000 again, which dated every feed in the year 58948.
   */
  @Test
  public void lastModifiedIsTheFeedTimeAsAnHttpDateInGmt() {
    // the trailing space has always been part of the value
    assertEquals("Thu, 24 Dec 2026 08:00:00 GMT ",
        GtfsRealtimeActionSupport.formatLastModified(1798099200000L));
    assertEquals("Thu, 01 Jan 1970 00:00:01 GMT ",
        GtfsRealtimeActionSupport.formatLastModified(1000L));
  }

  /**
   * Every GTFS-realtime response formats this header, on whichever request
   * thread serves it. A shared SimpleDateFormat mixes those calls together.
   */
  @Test
  public void concurrentResponsesEachGetTheirOwnTimestamp() throws Exception {
    final int threads = 8;
    final String[] expected = {
        "Thu, 24 Dec 2026 08:00:00 GMT ", "Sun, 09 Sep 2001 01:46:40 GMT ",
        "Sat, 20 Nov 2286 17:46:39 GMT ", "Thu, 01 Jan 1970 00:00:01 GMT "};
    final long[] timestamps = {1798099200000L, 1000000000000L, 9999999999000L, 1000L};

    ExecutorService pool = Executors.newFixedThreadPool(threads);
    try {
      final CyclicBarrier start = new CyclicBarrier(threads);
      List<Future<Integer>> results = new ArrayList<Future<Integer>>();
      for (int t = 0; t < threads; t++) {
        final int which = t % timestamps.length;
        results.add(pool.submit(new Callable<Integer>() {
          @Override
          public Integer call() throws Exception {
            start.await();
            int wrong = 0;
            for (int i = 0; i < 20000; i++) {
              String value;
              try {
                value = GtfsRealtimeActionSupport.formatLastModified(timestamps[which]);
              } catch (RuntimeException e) {
                value = null;
              }
              if (!expected[which].equals(value))
                wrong++;
            }
            return wrong;
          }
        }));
      }
      int wrong = 0;
      for (Future<Integer> result : results)
        wrong += result.get();
      assertEquals("responses with a wrong Last-Modified", 0, wrong);
    } finally {
      pool.shutdownNow();
    }
  }
}
