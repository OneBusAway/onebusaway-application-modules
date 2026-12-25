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
package org.onebusaway.presentation.impl.conversion;

import static org.junit.Assert.assertEquals;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.Test;

public class DateTimeConverterTest {

  private final DateTimeConverter _converter = new DateTimeConverter();

  @Test
  public void epochMillisecondsAreTakenAsIs() {
    assertEquals(1798099200000L, _converter.parse("1798099200000"));
  }

  @Test
  public void formattedTimesAreReadInTheServerTimeZone() throws Exception {
    long expected = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").parse("2026-12-24_08-15-30").getTime();
    assertEquals(expected, _converter.parse("2026-12-24_08-15-30"));
    assertEquals("2026-12-24_08-15-30", _converter.convertToString(null, new Date(expected)));
  }

  /**
   * The time= parameter of any request is parsed on that request's thread.
   * A shared SimpleDateFormat hands one request another request's time.
   */
  @Test
  public void concurrentRequestsEachGetTheirOwnTime() throws Exception {
    final int threads = 8;
    final String[] values = {
        "2026-12-24_08-15-30", "2001-09-09_01-46-40", "1999-01-02_03-04-05", "2038-11-30_23-59-59"};
    final long[] expected = new long[values.length];
    for (int i = 0; i < values.length; i++)
      expected[i] = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").parse(values[i]).getTime();

    ExecutorService pool = Executors.newFixedThreadPool(threads);
    try {
      final CyclicBarrier start = new CyclicBarrier(threads);
      List<Future<Integer>> results = new ArrayList<Future<Integer>>();
      for (int t = 0; t < threads; t++) {
        final int which = t % values.length;
        results.add(pool.submit(new Callable<Integer>() {
          @Override
          public Integer call() throws Exception {
            start.await();
            int wrong = 0;
            for (int i = 0; i < 20000; i++) {
              long parsed;
              try {
                parsed = _converter.parse(values[which]);
              } catch (RuntimeException e) {
                parsed = -1;
              }
              if (parsed != expected[which])
                wrong++;
            }
            return wrong;
          }
        }));
      }
      int wrong = 0;
      for (Future<Integer> result : results)
        wrong += result.get();
      assertEquals("requests given a wrong time", 0, wrong);
    } finally {
      pool.shutdownNow();
    }
  }
}
