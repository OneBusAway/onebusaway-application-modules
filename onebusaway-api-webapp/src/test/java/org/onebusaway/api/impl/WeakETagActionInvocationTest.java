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

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.struts2.ServletActionContext;
import org.apache.struts2.rest.DefaultHttpHeaders;
import org.apache.struts2.rest.HttpHeaders;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.opensymphony.xwork2.ActionContext;
import com.opensymphony.xwork2.ActionSupport;
import com.opensymphony.xwork2.ModelDriven;
import com.opensymphony.xwork2.util.ValueStack;

public class WeakETagActionInvocationTest {

  private static final Object MODEL = new Object() {
    @Override
    public int hashCode() {
      return 327633170;
    }
  };

  private static final String WEAK_ETAG = "W/\"327633170\"";

  public static class ModelAction extends ActionSupport implements ModelDriven<Object> {
    private static final long serialVersionUID = 1L;

    @Override
    public Object getModel() {
      return MODEL;
    }
  }

  /** Selects the target and applies the headers, as the plugin does. */
  private static class TestInvocation extends WeakETagActionInvocation {
    private static final long serialVersionUID = 1L;

    TestInvocation(Object action, HttpHeaders headers) {
      super(new HashMap<>(), true);
      this.action = action;
      this.stack = mock(ValueStack.class);
      this.httpHeaders = headers;
    }

    void respond(HttpServletRequest request, HttpServletResponse response) {
      selectTarget();
      if (httpHeaders != null && !hasErrors)
        httpHeaders.apply(request, response, target);
    }
  }

  private HttpServletRequest _request;
  private HttpServletResponse _response;

  @Before
  public void setup() {
    _request = mock(HttpServletRequest.class);
    _response = mock(HttpServletResponse.class);
    when(_request.getMethod()).thenReturn("GET");
    ActionContext.setContext(new ActionContext(new HashMap<>()));
    ServletActionContext.setRequest(_request);
  }

  @After
  public void teardown() {
    ActionContext.setContext(null);
  }

  @Test
  public void theETagIsWeakAndQuoted() {
    new TestInvocation(new ModelAction(), new DefaultHttpHeaders()).respond(_request, _response);
    verify(_response).setHeader("ETag", WEAK_ETAG);
    verify(_response).setStatus(200);
  }

  /** The plugin makes the headers itself when an action returns a String. */
  @Test
  public void anActionWithoutHeadersOfItsOwnAlsoGetsAWeakETag() {
    new TestInvocation(new ModelAction(), null).respond(_request, _response);
    verify(_response).setHeader("ETag", WEAK_ETAG);
  }

  @Test
  public void theStatusOfTheActionIsKept() {
    new TestInvocation(new ModelAction(), new DefaultHttpHeaders().withStatus(404)).respond(_request, _response);
    verify(_response).setHeader("ETag", WEAK_ETAG);
    verify(_response).setStatus(404);
  }

  @Test
  public void aMatchingIfNoneMatchIsNotModified() {
    when(_request.getHeader("If-None-Match")).thenReturn(WEAK_ETAG);
    new TestInvocation(new ModelAction(), new DefaultHttpHeaders()).respond(_request, _response);
    verify(_response).setStatus(304);
  }

  @Test
  public void aDifferentIfNoneMatchGetsTheFullResponse() {
    when(_request.getHeader("If-None-Match")).thenReturn("W/\"1\"");
    new TestInvocation(new ModelAction(), new DefaultHttpHeaders()).respond(_request, _response);
    verify(_response).setStatus(200);
  }

  /** The plugin sends its own no-cache headers for these. */
  @Test
  public void aResponseWithErrorsIsLeftToThePlugin() {
    ModelAction action = new ModelAction();
    action.addActionError("missing id");
    new TestInvocation(action, new DefaultHttpHeaders()).respond(_request, _response);
    verify(_response, never()).setHeader(eq("ETag"), anyString());
    verify(_response, never()).setStatus(anyInt());
  }
}
