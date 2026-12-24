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
import static org.junit.Assert.assertSame;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.Test;

import com.fasterxml.jackson.databind.SerializerProvider;

public class CustomJsonLibHandlerTest {

  private static final String EXPECTED = "{\"count\":0,\"items\":[],"
      + "\"label\":\"x\",\"name\":\"\",\"size\":0,\"tags\":{\"a\":\"1\"}}";

  private final CustomJsonLibHandler _handler = new CustomJsonLibHandler();

  @Test
  public void nullsAndOrderingFollowTheApiConventions() throws Exception {
    assertEquals(EXPECTED, serialize());
  }

  @Test
  public void jsonpWrapsTheBodyInTheCallback() throws Exception {
    StringWriter out = new StringWriter();
    _handler.fromObject(null, new Sample(), "success", out, "cb");
    assertEquals("cb(" + EXPECTED + ")", out.toString());
  }

  /**
   * Jackson caches the serializer it builds for each bean class on the
   * mapper's serializer provider. Replacing the provider for every response
   * throws that cache away, so every response rebuilt its serializers by
   * reflection (12% of server CPU under load).
   */
  @Test
  public void serializersAreBuiltOnceNotPerResponse() throws Exception {
    serialize();
    SerializerProvider afterFirst = _handler.mapper().getSerializerProvider();
    serialize();
    assertSame(afterFirst, _handler.mapper().getSerializerProvider());
  }

  @Test
  public void concurrentResponsesAreAllCorrect() throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<String>> results = new ArrayList<Future<String>>();
      for (int i = 0; i < 400; i++) {
        results.add(pool.submit(new Callable<String>() {
          @Override
          public String call() throws Exception {
            return serialize();
          }
        }));
      }
      for (Future<String> result : results)
        assertEquals(EXPECTED, result.get());
    } finally {
      pool.shutdownNow();
    }
  }

  private String serialize() throws Exception {
    StringWriter out = new StringWriter();
    _handler.fromObject(null, new Sample(), "success", out, null);
    return out.toString();
  }

  /** Declared out of alphabetical order, with a null of each kind. */
  public static class Sample {

    public String getName() {
      return null;
    }

    public String getLabel() {
      return "x";
    }

    public Long getCount() {
      return null;
    }

    public Integer getSize() {
      return null;
    }

    public List<String> getItems() {
      return null;
    }

    public Map<String, String> getTags() {
      Map<String, String> tags = new LinkedHashMap<String, String>();
      tags.put("b", null);
      tags.put("a", "1");
      return tags;
    }
  }
}
