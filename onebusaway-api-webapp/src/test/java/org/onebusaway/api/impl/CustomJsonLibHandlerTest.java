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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.servlet.http.HttpServletRequest;

import org.apache.struts2.StrutsStatics;
import org.junit.After;
import org.junit.Test;

import com.fasterxml.jackson.databind.SerializerProvider;
import com.opensymphony.xwork2.ActionContext;

public class CustomJsonLibHandlerTest {

  private static final String EXPECTED = "{\"count\":0,\"items\":[],"
      + "\"label\":\"x\",\"name\":\"\",\"size\":0,\"tags\":{\"a\":\"1\"}}";

  private final CustomJsonLibHandler _handler = new CustomJsonLibHandler();

  @After
  public void clearRequest() {
    ActionContext.setContext(null);
  }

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

  /** The names that common JSONP clients generate, and the forms they allow. */
  @Test
  public void functionNamesAreAcceptedAsCallbacks() throws Exception {
    String[] names = {"cb", "_cb", "$cb", "jQuery35104592_1766600000000",
        "angular.callbacks._0", "ng_jsonp_callback_0", "Ext.data.JsonP.callback1",
        "window.handlers[12]", "a.b[0].c"};
    for (String name : names) {
      assertEquals(name, name + "(" + EXPECTED + ")", respondToCallback(name));
      assertEquals(name, "application/javascript", _handler.getContentType());
    }
  }

  /** The callback is written into a script, so nothing but a name may pass. */
  @Test
  public void anythingElseIsIgnoredAndTheResponseIsPlainJson() throws Exception {
    String[] values = {"", " ", "alert(1)//", "alert(1);cb", "cb;", "cb cb", "cb\n", "a=b",
        "<script>", "a..b", ".a", "a.", "1a", "a[b]", "a['b']", "a[0", "a\u2028", "caf\u00e9",
        "a/**/", "`a`", String.join(".", Collections.nCopies(20000, "a"))};
    for (String value : values) {
      assertEquals(value, EXPECTED, respondToCallback(value));
      assertEquals(value, "application/json", _handler.getContentType());
    }
  }

  @Test
  public void withoutACallbackTheResponseIsPlainJson() throws Exception {
    assertEquals(EXPECTED, respondToCallback(null));
    assertEquals("application/json", _handler.getContentType());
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

  /** The body of a response to a request with this callback parameter. */
  private String respondToCallback(String callback) throws Exception {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getParameter("callback")).thenReturn(callback);
    Map<String, Object> context = new HashMap<String, Object>();
    context.put(StrutsStatics.HTTP_REQUEST, request);
    ActionContext.setContext(new ActionContext(context));
    StringWriter out = new StringWriter();
    _handler.fromObject(null, new Sample(), "success", out);
    return out.toString();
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
