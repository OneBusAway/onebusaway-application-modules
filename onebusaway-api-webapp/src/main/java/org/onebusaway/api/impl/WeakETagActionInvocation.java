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

import org.apache.struts2.rest.DefaultHttpHeaders;
import org.apache.struts2.rest.RestActionInvocation;

/**
 * Marks the ETag of a response as weak. The REST plugin otherwise sends the
 * hash code of the result as a strong, unquoted ETag, and Tomcat does not
 * compress a response that has a strong ETag.
 */
public class WeakETagActionInvocation extends RestActionInvocation {

  private static final long serialVersionUID = 1L;

  protected WeakETagActionInvocation(Map<String, Object> extraContext,
      boolean pushAction) {
    super(extraContext, pushAction);
  }

  /**
   * The plugin applies the headers right after it selects the target, so this
   * is the last chance to set the ETag, including for actions that do not
   * return headers of their own.
   */
  @Override
  protected void selectTarget() {
    super.selectTarget();
    if (hasErrors || target == null)
      return;
    if (httpHeaders == null)
      httpHeaders = new DefaultHttpHeaders(resultCode);
    if (httpHeaders instanceof DefaultHttpHeaders)
      ((DefaultHttpHeaders) httpHeaders).withETag("W/\"" + target.hashCode() + "\"");
  }
}
