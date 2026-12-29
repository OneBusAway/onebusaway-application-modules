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

import java.util.Map;

import org.apache.struts2.rest.RestActionProxyFactory;

import com.opensymphony.xwork2.ActionInvocation;
import com.opensymphony.xwork2.ActionProxy;

/**
 * Runs every API action through {@link WeakETagActionInvocation}.
 */
public class WeakETagActionProxyFactory extends RestActionProxyFactory {

  @Override
  public ActionProxy createActionProxy(String namespace, String actionName,
      String methodName, Map<String, Object> extraContext,
      boolean executeResult, boolean cleanupContext) {
    ActionInvocation invocation = new WeakETagActionInvocation(extraContext, true);
    container.inject(invocation);
    return createActionProxy(invocation, namespace, actionName, methodName,
        executeResult, cleanupContext);
  }
}
