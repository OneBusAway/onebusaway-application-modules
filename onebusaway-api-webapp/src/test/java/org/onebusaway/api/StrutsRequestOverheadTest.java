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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.apache.struts2.interceptor.validation.SkipValidation;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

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
  public void requestsAreNotLoggedOneLineEach() {
    assertEquals("false", constants().get("struts.rest.logger"));
  }

  /**
   * Without this, a request attribute that is not set is looked up again as
   * an OGNL expression on the value stack, which parses the attribute name as
   * an expression several times per request.
   */
  @Test
  public void missingRequestAttributesAreNotEvaluatedAsOgnl() {
    assertEquals("true", constants().get("struts.disableRequestAttributeValueStackLookup"));
  }

  /**
   * The stock "validation" interceptor looks for @SkipValidation on the action
   * method and every method it overrides, which throws and catches a
   * NoSuchMethodException per superclass on every request. No API action uses
   * that annotation, so the stack uses the plain validation interceptor.
   */
  @Test
  public void validationDoesNotSearchForSkipValidationOnEveryRequest() {
    Map<String, String> interceptors = new HashMap<String, String>();
    NodeList defs = _config.getElementsByTagName("interceptor");
    for (int i = 0; i < defs.getLength(); i++) {
      Element def = (Element) defs.item(i);
      interceptors.put(def.getAttribute("name"), def.getAttribute("class"));
    }
    List<String> stack = new ArrayList<String>();
    NodeList refs = _config.getElementsByTagName("interceptor-ref");
    for (int i = 0; i < refs.getLength(); i++)
      stack.add(((Element) refs.item(i)).getAttribute("name"));

    assertTrue("the stack no longer validates: " + stack, stack.contains("apiValidation"));
    assertTrue("the stock validation interceptor is back: " + stack, !stack.contains("validation"));
    assertEquals("com.opensymphony.xwork2.validator.ValidationInterceptor",
        interceptors.get("apiValidation"));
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

  private Map<String, String> constants() {
    Map<String, String> constants = new HashMap<String, String>();
    NodeList nodes = _config.getElementsByTagName("constant");
    for (int i = 0; i < nodes.getLength(); i++) {
      Element constant = (Element) nodes.item(i);
      constants.put(constant.getAttribute("name"), constant.getAttribute("value"));
    }
    return constants;
  }
}
