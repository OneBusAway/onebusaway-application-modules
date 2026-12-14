/**
 * Copyright (C) 2010 OpenPlans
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
package org.onebusaway.presentation.services.cachecontrol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.Test;

public class CacheServiceStatusTest {

  @Test
  public void statusOnlyReportsAnExistingCacheAtDebugLevel() {
    SiriCacheServiceImpl service = new SiriCacheServiceImpl();
    Logger logger = (Logger) LogManager.getLogger(CacheService.class);
    Level previous = logger.getLevel();
    List<String> diagnostics = new ArrayList<>();
    AbstractAppender appender = new AbstractAppender(
        "cache-status-test", null, null, true, Property.EMPTY_ARRAY) {
      @Override
      public void append(LogEvent event) {
        if (event.getLevel() == Level.DEBUG) {
          diagnostics.add(event.getMessage().getFormattedMessage());
        }
      }
    };
    appender.start();
    logger.addAppender(appender);
    try {
      logger.setLevel(Level.INFO);
      service.logStatus();
      assertNull("Logging off must not initialize the cache", service._cache);

      logger.setLevel(Level.DEBUG);
      service.logStatus();
      assertNull("Diagnostics must not initialize an unused cache", service._cache);
      assertEquals(0, diagnostics.size());

      service.store(1, "response");
      service.logStatus();
      assertEquals(1, diagnostics.size());
      assertEquals("response", service.retrieve(1));
    } finally {
      logger.removeAppender(appender);
      logger.setLevel(previous);
      appender.stop();
    }
  }
}
