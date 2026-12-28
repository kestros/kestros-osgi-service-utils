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

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.http.whiteboard.Preprocessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Refuses requests that change something when the browser hides which page sent them
 * (<code>Origin: null</code> and no <code>Referer</code>). A page on another website can ask for
 * that, and the Sling Referrer Filter up to 1.3.0 accepts it. Every other request is left to that
 * filter.
 *
 * <p>A preprocessor, like the Sling Referrer Filter: it runs before Sling authentication, so it
 * also covers the sign-in form and the OSGi console, which a Sling filter never sees.</p>
 *
 * <p>Can be removed when the starter ships org.apache.sling.security 1.3.2 or later.</p>
 */
@Component(service = Preprocessor.class,
        property = "osgi.http.whiteboard.context.select=(osgi.http.whiteboard.context.name=*)")
public class NullOriginPreprocessor implements Preprocessor {

  private static final Logger LOG = LoggerFactory.getLogger(NullOriginPreprocessor.class);

  /** The methods the Sling Referrer Filter checks by default. */
  private static final List<String> CHECKED_METHODS = Arrays.asList("POST", "PUT", "DELETE", "COPY",
          "MOVE");

  @Override
  public void init(FilterConfig filterConfig) throws ServletException {
    return;
  }

  @Override
  public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws
          IOException, ServletException {
    if (request instanceof HttpServletRequest && response instanceof HttpServletResponse
        && isSourceHidden((HttpServletRequest) request)) {
      LOG.warn("Refused a {} request with Origin: null and no Referer.",
              ((HttpServletRequest) request).getMethod());
      ((HttpServletResponse) response).sendError(HttpServletResponse.SC_FORBIDDEN);
      return;
    }
    chain.doFilter(request, response);
  }

  private static boolean isSourceHidden(HttpServletRequest request) {
    return CHECKED_METHODS.contains(request.getMethod())
           && "null".equals(StringUtils.trim(request.getHeader("Origin")))
           && StringUtils.isBlank(request.getHeader("Referer"))
           && !isSameOrigin(request);
  }

  /**
   * Behind a proxy that sends <code>Referrer-Policy: no-referrer</code>, Kestros' own forms arrive
   * with <code>Origin: null</code> too. The browser sets this header itself; a page cannot.
   */
  private static boolean isSameOrigin(HttpServletRequest request) {
    return "same-origin".equals(request.getHeader("Sec-Fetch-Site"));
  }

  @Override
  public void destroy() {
    return;
  }
}
