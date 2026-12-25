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
package org.onebusaway.api.actions.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.Before;
import org.junit.Test;

import com.opensymphony.xwork2.ActionInvocation;
import com.opensymphony.xwork2.ActionProxy;
import com.opensymphony.xwork2.config.ConfigurationException;
import com.opensymphony.xwork2.validator.ActionValidatorManager;

public class ApiValidationInterceptorTest {

  /** Like most API actions: no index(), create(), update() or destroy(). */
  public static class ShowOnly {
    public String show() {
      return "success";
    }
  }

  private ApiValidationInterceptor _interceptor;
  private ActionValidatorManager _validators;
  private ActionInvocation _invocation;
  private ActionProxy _proxy;

  @Before
  public void setup() throws Exception {
    _validators = mock(ActionValidatorManager.class);
    _interceptor = new ApiValidationInterceptor();
    _interceptor.setActionValidatorManager(_validators);
    _proxy = mock(ActionProxy.class);
    _invocation = mock(ActionInvocation.class);
    when(_invocation.getProxy()).thenReturn(_proxy);
    when(_invocation.getAction()).thenReturn(new ShowOnly());
    when(_invocation.invoke()).thenReturn("success");
  }

  @Test
  public void anExistingMethodIsValidatedAndInvoked() throws Exception {
    when(_proxy.getMethod()).thenReturn("show");
    assertEquals("success", _interceptor.intercept(_invocation));
    verify(_validators).validate(any(), nullable(String.class));
  }

  /** Struts turns the exception into a 404. */
  @Test
  public void aMethodTheActionDoesNotHaveIsRefused() throws Exception {
    for (String method : new String[] {"index", "create", "update", "destroy"}) {
      when(_proxy.getMethod()).thenReturn(method);
      try {
        _interceptor.intercept(_invocation);
        fail(method + " was accepted");
      } catch (ConfigurationException expected) {
        // the outcome under test
      }
    }
    verify(_invocation, never()).invoke();
  }
}
