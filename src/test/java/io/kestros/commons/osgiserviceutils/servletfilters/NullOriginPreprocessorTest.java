/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.kestros.commons.osgiserviceutils.servletfilters;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.junit.Before;
import org.junit.Test;

/**
 * Card 2775: a page on another website cannot hide where its request comes from.
 */
public class NullOriginPreprocessorTest {

  private static final String[] CHANGING_METHODS = {"POST", "PUT", "DELETE", "COPY", "MOVE"};
  private static final String HOST = "cms.example.com";

  private NullOriginPreprocessor filter;
  private HttpServletRequest request;
  private HttpServletResponse response;
  private FilterChain chain;

  @Before
  public void setUp() {
    filter = new NullOriginPreprocessor();
    request("POST");
  }

  private void request(String method) {
    request = mock(HttpServletRequest.class);
    response = mock(HttpServletResponse.class);
    chain = mock(FilterChain.class);
    when(request.getMethod()).thenReturn(method);
    when(request.getRequestURI()).thenReturn("/content/assets/zz-from-outside");
    when(request.getServerName()).thenReturn(HOST);
    when(request.getServerPort()).thenReturn(8080);
  }

  private void assertRefused() throws Exception {
    filter.doFilter(request, response, chain);
    verify(response).sendError(HttpServletResponse.SC_FORBIDDEN);
    verify(chain, never()).doFilter(any(), any());
  }

  private void assertPassedOn() throws Exception {
    filter.doFilter(request, response, chain);
    verify(chain).doFilter(request, response);
    verify(response, never()).sendError(anyInt());
  }

  @Test
  public void testNullOrigin_isRefusedForEveryChangingMethod() throws Exception {
    for (String method : CHANGING_METHODS) {
      request(method);
      when(request.getHeader("Origin")).thenReturn("null");
      assertRefused();
    }
  }

  @Test
  public void testNullOrigin_withBlankReferer_isRefused() throws Exception {
    when(request.getHeader("Origin")).thenReturn(" null ");
    when(request.getHeader("Referer")).thenReturn(" ");
    assertRefused();
  }

  @Test
  public void testNullOrigin_fromAnotherSite_isRefused() throws Exception {
    for (String site : new String[]{"cross-site", "same-site", "none", ""}) {
      request("POST");
      when(request.getHeader("Origin")).thenReturn("null");
      when(request.getHeader("Sec-Fetch-Site")).thenReturn(site);
      assertRefused();
    }
  }

  /**
   * Behind a proxy that sends Referrer-Policy: no-referrer, the browser sends Origin: null for the
   * sign-in form too, and says itself that the form is on the same origin.
   */
  @Test
  public void testNullOrigin_browserSaysSameOrigin_isPassedOn() throws Exception {
    when(request.getHeader("Origin")).thenReturn("null");
    when(request.getHeader("Sec-Fetch-Site")).thenReturn("same-origin");
    assertPassedOn();
  }

  /** The Sling Referrer Filter compares the Referer. */
  @Test
  public void testNullOrigin_withReferer_isPassedOn() throws Exception {
    when(request.getHeader("Origin")).thenReturn("null");
    when(request.getHeader("Referer")).thenReturn("http://" + HOST + "/x.html");
    assertPassedOn();
  }

  @Test
  public void testSameHost_isPassedOn() throws Exception {
    when(request.getHeader("Origin")).thenReturn("http://" + HOST + ":8080");
    assertPassedOn();
  }

  /** Refused by the Sling Referrer Filter, which knows the allowed hosts. */
  @Test
  public void testOtherHost_isPassedOn() throws Exception {
    when(request.getHeader("Origin")).thenReturn("https://evil.example");
    assertPassedOn();
  }

  @Test
  public void testOtherPortOnSameHost_isPassedOn() throws Exception {
    when(request.getHeader("Origin")).thenReturn("http://" + HOST + ":9000");
    assertPassedOn();
  }

  /** curl, Maven and other clients that are not browsers send neither header. */
  @Test
  public void testNeitherOriginNorReferer_isPassedOn() throws Exception {
    for (String method : CHANGING_METHODS) {
      request(method);
      assertPassedOn();
    }
  }

  @Test
  public void testReadingMethods_withNullOrigin_arePassedOn() throws Exception {
    for (String method : new String[]{"GET", "HEAD", "OPTIONS"}) {
      request(method);
      when(request.getHeader("Origin")).thenReturn("null");
      assertPassedOn();
    }
  }

  @Test
  public void testNotHttp_isPassedOn() throws Exception {
    ServletRequest plainRequest = mock(ServletRequest.class);
    ServletResponse plainResponse = mock(ServletResponse.class);
    filter.doFilter(plainRequest, plainResponse, chain);
    verify(chain).doFilter(plainRequest, plainResponse);
  }

  @Test
  public void testInitAndDestroy_doNothing() throws Exception {
    FilterConfig config = mock(FilterConfig.class);
    filter.init(config);
    filter.destroy();
    verifyNoInteractions(config);
  }
}
