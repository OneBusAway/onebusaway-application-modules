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

import com.opensymphony.xwork2.ActionInvocation;
import com.opensymphony.xwork2.config.ConfigurationException;
import com.opensymphony.xwork2.validator.ValidationInterceptor;

/**
 * Validation without the stock interceptor's search for @SkipValidation on
 * every request. It keeps that interceptor's other effect: a request for a
 * method the action does not have, such as a GET without an id on an action
 * that only has show(), ends in a 404 before the API key is checked.
 */
public class ApiValidationInterceptor extends ValidationInterceptor {

  private static final long serialVersionUID = 1L;

  @Override
  protected String doIntercept(ActionInvocation invocation) throws Exception {
    String method = invocation.getProxy().getMethod();
    try {
      invocation.getAction().getClass().getMethod(method);
    } catch (NoSuchMethodException e) {
      // Struts answers a ConfigurationException with a 404
      throw new ConfigurationException("Wrong method was defined as an action method: " + method, e);
    }
    return super.doIntercept(invocation);
  }
}
