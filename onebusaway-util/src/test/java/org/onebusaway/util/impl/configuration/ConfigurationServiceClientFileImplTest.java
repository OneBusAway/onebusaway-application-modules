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
package org.onebusaway.util.impl.configuration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.commons.io.FileUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ConfigurationServiceClientFileImplTest {

  private static final String CONFIG = "{\"config\":[{\"component\":\"agency_1\","
      + "\"key\":\"hideScheduleInfo\",\"value\":\"true\"}]}";

  @Rule
  public TemporaryFolder _folder = new TemporaryFolder();

  /** Counts reads of the config file and runs on a clock the test controls. */
  private static class CountingClient extends ConfigurationServiceClientFileImpl {
    int reads = 0;
    long now = 1000000L;

    CountingClient(String configFile) {
      super(configFile);
    }

    @Override
    HashMap<String, Object> readConfigFile() throws IOException {
      reads++;
      return super.readConfigFile();
    }

    @Override
    long now() {
      return now;
    }
  }

  @Test
  public void valuesAreReadFromTheFile() throws Exception {
    File file = _folder.newFile("config.json");
    FileUtils.writeStringToFile(file, CONFIG, "UTF-8");
    CountingClient client = new CountingClient(file.getPath());

    assertEquals("true", client.getItem("agency_1", "hideScheduleInfo"));
    assertNull(client.getItem("agency_2", "hideScheduleInfo"));
    assertEquals(1, client.reads);
  }

  /**
   * Most deployments have no config file. Every lookup used to try to open
   * it again, throwing and logging each time: several lookups per API request.
   */
  @Test
  public void aMissingFileIsNotReadAgainOnEveryLookup() throws Exception {
    File missing = new File(_folder.getRoot(), "missing.json");
    CountingClient client = new CountingClient(missing.getPath());

    for (int i = 0; i < 500; i++)
      assertNull(client.getItem("agency_1", "hideScheduleInfo"));

    assertEquals(1, client.reads);
  }

  @Test
  public void aFileThatAppearsLaterIsPickedUpOnTheNextRetry() throws Exception {
    File file = new File(_folder.getRoot(), "later.json");
    CountingClient client = new CountingClient(file.getPath());
    assertNull(client.getItem("agency_1", "hideScheduleInfo"));

    FileUtils.writeStringToFile(file, CONFIG, "UTF-8");
    assertNull("not retried before the retry interval",
        client.getItem("agency_1", "hideScheduleInfo"));

    client.now += ConfigurationServiceClientFileImpl.MISSING_FILE_RETRY_MILLIS + 1;
    assertEquals("true", client.getItem("agency_1", "hideScheduleInfo"));
    assertEquals(2, client.reads);
  }

  /** A lookup during the first read must not answer as if there were no file. */
  @Test
  public void aLookupDuringTheFirstReadWaitsForIt() throws Exception {
    File file = _folder.newFile("slow.json");
    FileUtils.writeStringToFile(file, CONFIG, "UTF-8");
    CountDownLatch reading = new CountDownLatch(1);
    CountDownLatch secondStarted = new CountDownLatch(1);
    CountDownLatch finishRead = new CountDownLatch(1);
    CountingClient client = new CountingClient(file.getPath()) {
      @Override
      HashMap<String, Object> readConfigFile() throws IOException {
        reading.countDown();
        try {
          finishRead.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
          throw new IOException(e);
        }
        return super.readConfigFile();
      }
    };
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      Future<String> first = executor.submit(() -> client.getItem("agency_1", "hideScheduleInfo"));
      assertTrue(reading.await(10, TimeUnit.SECONDS));
      Future<String> second = executor.submit(() -> {
        secondStarted.countDown();
        return client.getItem("agency_1", "hideScheduleInfo");
      });
      assertTrue(secondStarted.await(10, TimeUnit.SECONDS));
      try {
        second.get(200, TimeUnit.MILLISECONDS);
        fail("answered before the file was read");
      } catch (TimeoutException expected) {
        // waiting for the read, as it should
      }
      finishRead.countDown();

      assertEquals("true", first.get(10, TimeUnit.SECONDS));
      assertEquals("true", second.get(10, TimeUnit.SECONDS));
      assertEquals(1, client.reads);
    } finally {
      finishRead.countDown();
      executor.shutdownNow();
    }
  }
}
