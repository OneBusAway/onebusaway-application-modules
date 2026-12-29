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
package org.onebusaway.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Method;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;

import org.apache.struts2.interceptor.validation.SkipValidation;
import org.junit.Before;
import org.junit.Test;
import org.onebusaway.api.impl.WeakETagActionProxyFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.w3c.dom.Document;

/**
 * Settings of the REST stack that every API request pays for.
 */
public class StrutsRequestOverheadTest {

  private static final String ACTIONS_PACKAGE = "org.onebusaway.api.actions";

  private Document _config;

  @Before
  public void loadConfig() throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setValidating(false);
    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    DocumentBuilder builder = factory.newDocumentBuilder();
    try (InputStream in = getClass().getResourceAsStream("/struts-onebusaway-api-webapp.xml")) {
      _config = builder.parse(in);
    }
  }

  /**
   * The REST plugin otherwise writes an INFO line for every request, through
   * the one lock of the log appender.
   */
  @Test
  public void requestsAreNotLoggedOneLineEach() throws Exception {
    assertEquals("false", constant("struts.rest.logger"));
  }

  /**
   * Without this, a request attribute that is not set is looked up again as
   * an OGNL expression on the value stack, which parses the attribute name as
   * an expression several times per request.
   */
  @Test
  public void missingRequestAttributesAreNotEvaluatedAsOgnl() throws Exception {
    assertEquals("true", constant("struts.disableRequestAttributeValueStackLookup"));
  }

  /** Tomcat does not compress a response that has a strong ETag. */
  @Test
  public void responsesHaveWeakETags() throws Exception {
    assertEquals("weakETag", constant("struts.actionProxyFactory"));
    assertEquals(WeakETagActionProxyFactory.class.getName(), xpath(
        "//bean[@type='com.opensymphony.xwork2.ActionProxyFactory'][@name='weakETag']/@class"));
  }

  /**
   * The stock "validation" interceptor looks for @SkipValidation on the action
   * method and every method it overrides, which throws and catches a
   * NoSuchMethodException per superclass on every request. No API action uses
   * that annotation, so the stack uses one without the search.
   */
  @Test
  public void validationDoesNotSearchForSkipValidationOnEveryRequest() throws Exception {
    assertEquals("0", xpath("count(//interceptor-ref[@name='validation'])"));
    assertEquals("1", xpath("count(//interceptor-ref[@name='apiValidation'])"));
    assertEquals("org.onebusaway.api.actions.api.ApiValidationInterceptor",
        xpath("//interceptor[@name='apiValidation']/@class"));
  }

  @Test
  public void noApiActionReliesOnSkipValidation() throws Exception {
    ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
    scanner.addIncludeFilter(new AssignableTypeFilter(Object.class));
    int scanned = 0;
    for (BeanDefinition candidate : scanner.findCandidateComponents(ACTIONS_PACKAGE)) {
      Class<?> type = Class.forName(candidate.getBeanClassName());
      scanned++;
      for (Method method : type.getMethods()) {
        assertTrue(method + " uses @SkipValidation, which the API stack does not honor",
            !method.isAnnotationPresent(SkipValidation.class));
      }
    }
    assertTrue("found no action classes to check", scanned > 20);
  }

  private String constant(String name) throws Exception {
    return xpath("//constant[@name='" + name + "']/@value");
  }

  private String xpath(String expression) throws Exception {
    return XPathFactory.newInstance().newXPath().evaluate(expression, _config);
  }
}
