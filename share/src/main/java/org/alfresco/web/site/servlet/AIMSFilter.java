/*
 * Copyright 2005 - 2025 Alfresco Software Limited.
 *
 * This file is part of the Alfresco software.
 * If the software was purchased under a paid Alfresco license, the terms of the paid license agreement will prevail.
 * Otherwise, the software is provided under the following open source license terms:
 *
 * Alfresco is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Alfresco is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Alfresco. If not, see <http://www.gnu.org/licenses/>.
 */
package org.alfresco.web.site.servlet;

import org.alfresco.error.AlfrescoRuntimeException;
import org.alfresco.web.site.servlet.config.AIMSConfig;
import org.alfresco.web.site.servlet.config.CustomAuthorizationRequestResolver;
import org.alfresco.web.site.servlet.config.SecurityUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.json.JSONException;
import org.json.JSONObject;
import org.owasp.encoder.Encode;
import org.springframework.context.ApplicationContext;
import org.springframework.extensions.surf.FrameworkUtil;
import org.springframework.extensions.surf.RequestContext;
import org.springframework.extensions.surf.ServletUtil;
import org.springframework.extensions.surf.UserFactory;
import org.springframework.extensions.surf.exception.ConnectorServiceException;
import org.springframework.extensions.surf.exception.RequestContextException;
import org.springframework.extensions.surf.exception.UserFactoryException;
import org.springframework.extensions.surf.site.AuthenticationUtil;
import org.springframework.extensions.surf.support.AlfrescoUserFactory;
import org.springframework.extensions.surf.support.ServletRequestContextFactory;
import org.springframework.extensions.surf.support.ThreadLocalRequestContext;
import org.springframework.extensions.webscripts.Status;
import org.springframework.extensions.webscripts.connector.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationDetailsSource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.ClientAuthorizationRequiredException;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.OAuth2RefreshTokenGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.RestClientRefreshTokenTokenResponseClient;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistration.ProviderDetails;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.converter.ClaimTypeConverter;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.security.web.util.ThrowableAnalyzer;
import org.springframework.security.web.util.UrlUtils;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.support.WebApplicationContextUtils;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import java.util.Collection;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.Objects.requireNonNull;

import static org.alfresco.web.site.servlet.config.IdentityServiceMetadataKey.ACCESS_TOKEN_ISSUER;
import static org.alfresco.web.site.servlet.config.SecurityUtils.toMultiMap;
import static org.alfresco.web.site.servlet.config.SecurityUtils.isAuthorizationResponse;
import static org.alfresco.web.site.servlet.config.SecurityUtils.convert;

public class AIMSFilter implements Filter
{
    private static final Log LOGGER = LogFactory.getLog(AIMSFilter.class);

    private ApplicationContext context;
    private ConnectorService connectorService;
    private SlingshotLoginController loginController;
    private AIMSLogoutHandler logoutHandler;

    private boolean enabled = false;

    private String principalAttribute;

    public static final String ALFRESCO_ENDPOINT_ID = "alfresco";
    public static final String ALFRESCO_API_ENDPOINT_ID = "alfresco-api";
    public static final String SHARE_AIMS_LOGOUT = "/page/aims/logout";
    public static final String SHARE_PAGE = "/page";
    public static final String DEFAULT_AUTHORIZATION_REQUEST_BASE_URI = "/oauth2/authorization";
    public static final String SHARE_AIMS_LOGIN_PAGE = "/page/aims-login";
    public static final String SHARE_AIMS_DOLOGIN = "/page/aims-dologin";
    public static final String SHARE_PROXY_SLINGSHOT_NODE_CONTENT = "/proxy/alfresco/slingshot/node/content";
    public static final String USE_IDP = "useIdp";

    /**
     * Reason reported when the IdP authenticated the user but the repository refused to authorize him (401/403) -
     * most likely a deauthorized (or disabled) user.
     */
    public static final String AIMS_ERROR_NOT_AUTHORIZED = "notAuthorized";
    /** The login could not be completed for any other reason (no ticket returned by the repository). */
    public static final String AIMS_ERROR_LOGIN_FAILED = "loginFailed";
    public static final String[] BASE_ENDPOINTS_TO_REDIRECT = {
        SHARE_PAGE,
        SHARE_AIMS_LOGOUT,
        SHARE_PROXY_SLINGSHOT_NODE_CONTENT
    };

    private ClientRegistrationRepository clientRegistrationRepository;
    private OAuth2AuthorizedClientService oauth2ClientService;
    private final RedirectStrategy authorizationRedirectStrategy;
    private OAuth2AuthorizationRequestResolver authorizationRequestResolver;
    private RequestCache requestCache;
    private AuthorizationRequestRepository<OAuth2AuthorizationRequest> authorizationRequestRepository;
    private final AuthenticationDetailsSource<HttpServletRequest, ?> authenticationDetailsSource = new WebAuthenticationDetailsSource();
    private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();
    private final OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> accessTokenResponseClient = new RestClientAuthorizationCodeTokenResponseClient();
    private final OAuth2AccessTokenResponseClient<OAuth2RefreshTokenGrantRequest> refreshTokenResponseClient = new RestClientRefreshTokenTokenResponseClient();
    private final ConcurrentHashMap<String, Object> userLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, NimbusJwtDecoder> accessTokenJwtDecoderCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, NimbusJwtDecoder> idTokenJwtDecoderCache = new ConcurrentHashMap<>();
    private ThrowableAnalyzer throwableAnalyzer;
    private Set<SignatureAlgorithm> signatureAlgorithms;
    private final GrantedAuthoritiesMapper authoritiesMapper = (authorities) -> {
        return authorities;
    };
    private final OAuth2UserService<OidcUserRequest, OidcUser> userService = new OidcUserService();
    private String clientId;
    private String audience;
    private String shareContext;
    private List<String> endpointsToRedirect = new ArrayList<>();
    private boolean allowIdpBypass;

    private static final String BYPASS_AIMS_SESSION_KEY = "aims.bypass";
    private static final Pattern ENCODED_OCTET_PATTERN = Pattern.compile("%[0-9a-fA-F]{2}");


    public AIMSFilter()
    {
        this.authorizationRedirectStrategy = new DefaultRedirectStrategy();
    }

    /**
     * Initialize the filter
     *
     * @param filterConfig
     * @throws ServletException
     */
    public void init(FilterConfig filterConfig) throws ServletException
    {
        // Info
        if (LOGGER.isInfoEnabled())
        {
            LOGGER.info("Initializing the AIMS filter.");
        }

        this.context = WebApplicationContextUtils.getRequiredWebApplicationContext(filterConfig.getServletContext());

        AIMSConfig config = (AIMSConfig) this.context.getBean("aims.config");
        this.enabled = config.isEnabled();
        if (this.enabled)
        {
            this.clientId = config.getResource();
            this.principalAttribute = config.getPrincipalAttribute();
            this.audience = config.getAudience();
            this.signatureAlgorithms = resolveSignatureAlgorithms(config.getSignatureAlgorithms());
            // OIDC Specific Setup
            clientRegistrationRepository = context.getBean(ClientRegistrationRepository.class);
            oauth2ClientService = context.getBean(OAuth2AuthorizedClientService.class);
            this.requestCache = new HttpSessionRequestCache();
            this.authorizationRequestResolver = new CustomAuthorizationRequestResolver(clientRegistrationRepository,
                                                                                       DEFAULT_AUTHORIZATION_REQUEST_BASE_URI,
                                                                                       config);
            this.authorizationRequestRepository = new HttpSessionOAuth2AuthorizationRequestRepository();
            this.throwableAnalyzer = new SecurityUtils.DefaultThrowableAnalyzer();
            this.shareContext = config.getShareContext();

            // Add base endpoints to redirect list
            Collections.addAll(this.endpointsToRedirect, BASE_ENDPOINTS_TO_REDIRECT);

            // Add extra endpoints (from config) to redirect list
            String[] extraEndpointsToRedirect = config.getExtraEndpointsToRedirect();
            if (extraEndpointsToRedirect != null && extraEndpointsToRedirect.length > 0)
            {
                Collections.addAll(this.endpointsToRedirect, extraEndpointsToRedirect);
            }
            this.allowIdpBypass = config.isAllowIdpBypass();

            // Used to terminate the IdP session when the repository refuses to authorize an IdP authenticated user.
            try
            {
                this.logoutHandler = this.context.getBean(AIMSLogoutHandler.class);
            }
            catch (Exception e)
            {
                LOGGER.warn("AIMSLogoutHandler is not available. A login rejected by the repository will not be able"
                                + " to terminate the IdP session: " + e.getMessage());
            }
        }
        this.connectorService = (ConnectorService) context.getBean("connector.service");
        this.loginController = (SlingshotLoginController) context.getBean("loginController");

        // Info
        if (LOGGER.isInfoEnabled())
        {
            LOGGER.info("AIMS filter initialized.");
        }
    }

    /**
     * @param sreq  Servlet Request
     * @param sres  Servlet Response
     * @param chain Filter Chain
     * @throws IOException
     * @throws ServletException
     */
    public void doFilter(ServletRequest sreq, ServletResponse sres, FilterChain chain)
        throws IOException, ServletException
    {
        HttpServletRequest request = (HttpServletRequest) sreq;
        HttpServletResponse response = (HttpServletResponse) sres;
        HttpSession session = request.getSession();
        boolean isAuthenticated = false;
        /**
         * check if authentication is done.
         */
        if (null != session && this.enabled)
        {
            SecurityContext attribute = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            if (null != attribute)
            {
                isAuthenticated = attribute.getAuthentication()
                    .isAuthenticated();

                /**
                 * Check if token existing token is valid or expired.
                 */
                if (isAuthenticated)
                {
                    try
                    {
                        OAuth2LoginAuthenticationToken oAuth2LoginAuthenticationToken =
                            (OAuth2LoginAuthenticationToken) attribute.getAuthentication();
                        OAuth2AccessToken oAuth2AccessToken = oAuth2LoginAuthenticationToken.getAccessToken();
                        if (isAuthTokenExpired(oAuth2AccessToken.getExpiresAt()))
                        {
                            refreshToken(attribute, session);
                        }
                    }
                    catch (Exception oauth2AuthenticationException)
                    {
                        LOGGER.error("Resulted in Error while doing refresh token "
                                         + oauth2AuthenticationException.getMessage());
                        session.invalidate();
                        if (!request.getRequestURI()
                            .contains(this.shareContext + SHARE_AIMS_LOGOUT))
                        {
                            isAuthenticated = false;
                        }
                    }
                }
            }
        }

        if (!isAuthenticated && this.enabled && isEndpointToRedirect(request) && !isBypassRequest(request))
        {
            /**
             // Match the request that came from Idp (redirect uri)
             */
            if (this.matchesAuthorizationResponse(request))
            {
                this.processAuthorizationResponse(request, response, session);
            }
            else
            {
                try
                {

                    // Bypass the AIMS login page where we handle the redirect url to include query and fragments
                    if (isSsoExemptPage(request))
                    {
                        chain.doFilter(request, response);
                        return;
                    }

                    // Check if the request is to aims-dologin where we have the correct redirect URL, if not, redirect
                    // to the aims login page
                    if (!request.getRequestURI().contains(SHARE_AIMS_DOLOGIN))
                    {
                        this.sendRedirectForPreLogin(request, response);
                        return;
                    }

                    this.requestCache.saveRequest(request, response);
                    OAuth2AuthorizationRequest authorizationRequest =
                        this.authorizationRequestResolver.resolve(request, this.clientId);
                    if (authorizationRequest != null)
                    {
                        this.sendRedirectForAuthorization(request, response, authorizationRequest);
                        return;
                    }
                }
                catch (Exception var11)
                {
                    this.unsuccessfulRedirectForAuthorization(response);
                    return;
                }

                try
                {
                    chain.doFilter(request, response);
                }
                catch (IOException var9)
                {
                    throw var9;
                }
                catch (Exception var10)
                {
                    Throwable[] causeChain = this.throwableAnalyzer.determineCauseChain(var10);
                    ClientAuthorizationRequiredException authzEx =
                        (ClientAuthorizationRequiredException) this.throwableAnalyzer.getFirstThrowableOfType(
                            ClientAuthorizationRequiredException.class, causeChain);
                    if (authzEx != null)
                    {
                        try
                        {
                            OAuth2AuthorizationRequest authorizationRequest =
                                this.authorizationRequestResolver.resolve(request, authzEx.getClientRegistrationId());
                            if (authorizationRequest == null)
                            {
                                throw authzEx;
                            }

                            this.sendRedirectForAuthorization(request, response, authorizationRequest);
                            this.requestCache.saveRequest(request, response);
                        }
                        catch (Exception var8)
                        {
                            this.unsuccessfulRedirectForAuthorization(response);
                        }

                    }
                    else if (var10 instanceof ServletException)
                    {
                        throw (ServletException) var10;
                    }
                    else if (var10 instanceof RuntimeException)
                    {
                        throw (RuntimeException) var10;
                    }
                    else
                    {
                        throw new RuntimeException(var10);
                    }
                }
            }
        }
        else
        {
            // OAUTH redirected to aims-dologin, so now we need to redirect back to the original URL
            if (request.getRequestURI().contains(SHARE_AIMS_DOLOGIN))
            {
                this.sendRedirectToOriginalTarget(request, response);
                return;
            }

            // Clear the bypass flag on AIMS logout as a safety net for reused sessions.
            if (request.getRequestURI().contains(this.shareContext + SHARE_AIMS_LOGOUT))
            {
                HttpSession logoutSession = request.getSession(false);
                if (logoutSession != null)
                {
                    logoutSession.removeAttribute(BYPASS_AIMS_SESSION_KEY);
                }
            }

            chain.doFilter(sreq, sres);
        }
    }

    private boolean isEndpointToRedirect(HttpServletRequest request)
    {
        String uri = request.getRequestURI();
        for (String endpoint : endpointsToRedirect)
        {
            if (uri.contains(this.shareContext + endpoint))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Pages that must never trigger an SSO redirect, even though they live under {@code /page}.
     * <ul>
     *     <li>{@link #SHARE_AIMS_LOGIN_PAGE} - pre-login page building the redirect URL (query + fragment).</li>
     * </ul>
     *
     * @param request HTTP Servlet Request
     * @return true if the request targets a page that must be served without SSO redirection
     */
    private boolean isSsoExemptPage(HttpServletRequest request)
    {
        String uri = request.getRequestURI();
        return uri.contains(SHARE_AIMS_LOGIN_PAGE);
    }

    /**
     * Returns true if this request should bypass AIMS/SSO and use the built-in Share login form.
     * Requires {@code aims.allowIdpBypass=true} (master switch, disabled by default) and a
     * {@code /page} URI. Activated by {@code ?useIdp=false}; flag is stored in session so the
     * subsequent form POST to {@code /page/dologin} also bypasses without the parameter.
     *
     * @param request HTTP Servlet Request
     * @return true if the request should bypass AIMS/SSO login
     */
    private boolean isBypassRequest(HttpServletRequest request)
    {
        if (!this.allowIdpBypass)
        {
            return false;
        }

        // Restrict bypass to /page/* URIs only; proxy/content endpoints must not skip SSO.
        String uri = request.getRequestURI();
        if (!uri.contains(this.shareContext + SHARE_PAGE))
        {
            return false;
        }

        String useIdpParam = request.getParameter(USE_IDP);

        if ("true".equalsIgnoreCase(useIdpParam))
        {
            return cancelBypass(request, uri);
        }

        if ("false".equalsIgnoreCase(useIdpParam))
        {
            return activateBypass(request, uri);
        }

        return isBypassActiveInSession(request, uri);
    }

    private boolean cancelBypass(HttpServletRequest request, String uri)
    {
        HttpSession session = request.getSession(false);
        if (session != null)
        {
            session.removeAttribute(BYPASS_AIMS_SESSION_KEY);
        }
        LOGGER.warn("AIMS SSO bypass cancelled via useIdp=true. IP: " + request.getRemoteAddr() + " URI: " + uri);
        return false;
    }

    private boolean activateBypass(HttpServletRequest request, String uri)
    {
        // Use getSession(true) so the flag is not lost on a brand-new session.
        HttpSession session = request.getSession(true);
        session.setAttribute(BYPASS_AIMS_SESSION_KEY, Boolean.TRUE);
        LOGGER.warn("AIMS SSO bypass activated via useIdp=false. IP: " + request.getRemoteAddr() + " URI: " + uri);
        return true;
    }

    private boolean isBypassActiveInSession(HttpServletRequest request, String uri)
    {
        // No parameter — honour the flag already set in this session (covers POST to /page/dologin).
        HttpSession existingSession = request.getSession(false);
        if (existingSession != null && Boolean.TRUE.equals(existingSession.getAttribute(BYPASS_AIMS_SESSION_KEY)))
        {
            if (LOGGER.isDebugEnabled())
            {
                LOGGER.debug("AIMS SSO bypass continuing from session. IP: " + request.getRemoteAddr() + " URI: " + uri);
            }
            return true;
        }

        return false;
    }


    /**
     * Completes the Share side of the AIMS login: gets an alfTicket from the repository for the user authenticated
     * by the Identity Provider and, only if the repository accepted him, populates the session with the Share
     * user identity, the connector ticket and the credentials.
     *
     * <p>Note that being authenticated by the IdP does not mean the user is allowed to use the repository: a
     * deauthorized (or disabled) user is authenticated by Keycloak but the repository answers 403 when asking for a
     * ticket. In that case nothing must be stored in the session, otherwise the session would look "authenticated"
     * to the filter while having no Share user, which makes Share fall back to the internal login form (MNT - login
     * page displayed for a deauthorized user even with enforced SSO).</p>
     *
     * @param request              HTTP Servlet Request
     * @param response             HTTP Servlet Response
     * @param session              HTTP Session
     * @param authenticationResult OAuth2LoginAuthenticationToken
     * @return {@code null} when the login completed successfully, otherwise the failure reason
     *         ({@link #AIMS_ERROR_NOT_AUTHORIZED} or {@link #AIMS_ERROR_LOGIN_FAILED})
     */
    private String onSuccess(HttpServletRequest request, HttpServletResponse response, HttpSession session,
                             OAuth2LoginAuthenticationToken authenticationResult)
    {
        // Info
        if (LOGGER.isInfoEnabled())
        {
            LOGGER.info("Completing the AIMS authentication.");
        }

        String username = authenticationResult.getPrincipal()
            .getAttribute(this.principalAttribute);
        String accessToken = authenticationResult.getAccessToken()
            .getTokenValue();

        String alfTicket;
        try
        {
            // Init request context for further use on getting user
            this.initRequestContext(request, response);

            // Get the alfTicket from repo, using the JWT token from Idp
            alfTicket = this.getAlfTicket(session, username, accessToken);
        }
        catch (RepositoryAuthorizationException e)
        {
            LOGGER.error("The repository refused to authorize the user '" + e.getUsername() + "' (HTTP " + e.getStatusCode()
                             + "). The user is most likely deauthorized or disabled - aborting the AIMS login.");
            return AIMS_ERROR_NOT_AUTHORIZED;
        }
        catch (Exception e)
        {
            throw new AlfrescoRuntimeException("Failed to complete AIMS authentication process.", e);
        }

        if (alfTicket == null)
        {
            LOGGER.error("Could not get an alfTicket from Repository.");
            return AIMS_ERROR_LOGIN_FAILED;
        }

        try
        {
            synchronized (session)
            {
                // Ensure User ID is in session so the web-framework knows we have logged in
                session.setAttribute(UserFactory.SESSION_ATTRIBUTE_KEY_USER_ID, username);
                session.setAttribute(UserFactory.SESSION_ATTRIBUTE_EXTERNAL_AUTH_AIMS, true);
            }

            // Set the alfTicket into connector's session for further use on repo calls (will be set on the RemoteClient)
            Connector connector = this.connectorService.getConnector(ALFRESCO_ENDPOINT_ID, username, session);
            connector.getConnectorSession()
                .setParameter(AlfrescoAuthenticator.CS_PARAM_ALF_TICKET, alfTicket);

            // Set credential username for further use on repo
            // if there is no pass, as in our case, there will be a "X-Alfresco-Remote-User" header set using this value
            CredentialVault vault = FrameworkUtil.getCredentialVault(session, username);
            Credentials credentials = vault.newCredentials(AlfrescoUserFactory.ALFRESCO_ENDPOINT_ID);
            credentials.setProperty(Credentials.CREDENTIAL_USERNAME, username);
            vault.store(credentials);

            // Inform the Slingshot login controller of a successful login attempt as further processing may be required ?
            this.loginController.beforeSuccess(request, response);

            // Initialise the user metadata object used by some web scripts
            this.initUser(request);
        }
        catch (Exception e)
        {
            throw new AlfrescoRuntimeException("Failed to complete AIMS authentication process.", e);
        }

        return null;
    }

    /**
     * Aborts a login that the Identity Provider accepted but the repository rejected.
     * <p>
     * Every trace of the authentication is removed from Share (authorized client, Spring Security context,
     * Share user attributes and the session itself) and the IdP session is terminated as well. Terminating the
     * IdP session is mandatory: if it were left alive, the next request on {@code /page/*} would be silently
     * re-authenticated by the IdP and the user would end up in an infinite login loop. The IdP is then asked to
     * send the user back to the Share entry point: the SSO flow is re-entered with no IdP session, so the user
     * stops on the IdP (Keycloak) login screen, which is the expected behaviour for a refused login.
     * <p>
     * Aborting is deliberately stateless: no "rejected" or "deauthorized" marker is stored anywhere in Share.
     * The authorization verdict is re-derived on every login attempt from a live repository ticket call (which is
     * itself issued with a {@code noCache} parameter), so if the user is re-authorized in the repository after an
     * abort, the very next login succeeds with no further clean-up, cache eviction or administrative action. The
     * only residual effect is that the user has to authenticate against the IdP again, since the IdP session was
     * terminated here.
     *
     * @param request              HTTP Servlet Request
     * @param response             HTTP Servlet Response
     * @param session              HTTP Session
     * @param authenticationResult the IdP authentication that has been rejected by the repository
     * @param reason               the failure reason, reported in the logs
     * @throws IOException if the response cannot be written
     */
    private void abortLogin(HttpServletRequest request, HttpServletResponse response, HttpSession session,
                            OAuth2LoginAuthenticationToken authenticationResult, String reason)
        throws IOException
    {
        LOGGER.warn("Aborting the AIMS login (reason: " + reason + "). The Share and the IdP sessions are terminated.");

        // 1 - do not keep any token for a user the repository does not accept.
        //     The client is keyed by the authentication name (see OAuth2AuthorizedClientService#saveAuthorizedClient),
        //     which is not the same as the principal toString().
        try
        {
            this.oauth2ClientService.removeAuthorizedClient(authenticationResult.getClientRegistration()
                                                                .getRegistrationId(), authenticationResult.getName());
        }
        catch (Exception e)
        {
            LOGGER.warn("Could not remove the authorized client for the rejected login: " + e.getMessage());
        }

        // 2 - clear every trace of the authentication from Share
        clearAuthenticatedSession(request, response, session);

        // 3 - where the IdP has to send the user back once its session is terminated: the Share entry point.
        //     Re-entering the SSO flow without an IdP session leaves the user on the IdP login screen.
        String ssoReentryUrl = buildSsoReentryUrl(request);

        // 4 - terminate the IdP session, otherwise the next /page request would silently re-authenticate (loop)
        if (!logoutFromIdp(request, response, authenticationResult, ssoReentryUrl))
        {
            // The IdP session could not be terminated: sending the user back into the SSO flow would
            // re-authenticate him straight away and loop, so the request is refused here instead.
            LOGGER.warn("The AIMS login for user '" + authenticationResult.getName() + "' was aborted (reason: "
                + reason + ") but the IdP session could not be terminated (no end session endpoint "
                + "available, or the response was already committed). Returning 403 instead of "
                + "re-entering the SSO flow, to avoid an immediate re-authentication loop.");
            if (!response.isCommitted())
            {
                response.sendError(HttpServletResponse.SC_FORBIDDEN,"The repository refused to authorize this user.");
            }
        }
    }

    /**
     * Removes the Spring Security context, the Share user attributes and the saved request, then invalidates
     * the session so that nothing "half authenticated" survives the aborted login.
     */
    private void clearAuthenticatedSession(HttpServletRequest request, HttpServletResponse response,
                                           HttpSession session)
    {
        SecurityContextHolder.clearContext();

        try
        {
            this.requestCache.removeRequest(request, response);
        }
        catch (Exception e)
        {
            LOGGER.debug("Could not remove the cached request of an aborted login: " + e.getMessage());
        }

        try
        {
            synchronized (session)
            {
                session.removeAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
                session.removeAttribute(UserFactory.SESSION_ATTRIBUTE_KEY_USER_ID);
                session.removeAttribute(UserFactory.SESSION_ATTRIBUTE_EXTERNAL_AUTH_AIMS);
                session.removeAttribute(BYPASS_AIMS_SESSION_KEY);
            }
            session.invalidate();
        }
        catch (IllegalStateException e)
        {
            // Session already invalidated - nothing else to clean up.
            LOGGER.debug("Session already invalidated while aborting a login: " + e.getMessage());
        }
    }

    /**
     * Builds the absolute URL of the Share entry point, sent to the IdP as the post logout redirect URI.
     * <p>
     * Because the IdP session has just been terminated, landing there re-enters the SSO flow and the user
     * stops on the IdP (Keycloak) login screen: the login is refused and the IdP login screen stays visible,
     * which is the behaviour expected for a user the repository does not authorize.
     */
    private String buildSsoReentryUrl(HttpServletRequest request)
    {
        return UriComponentsBuilder.fromUriString(UrlUtils.buildFullRequestUrl(request))
            .replacePath(request.getContextPath() + SHARE_PAGE + "/")
            .replaceQuery(null)
            .fragment(null)
            .build()
            .encode()
            .toUriString();
    }

    /**
     * Redirects to the IdP end session endpoint, asking it to send the user back to the given URL.
     *
     * @return true if the redirect to the IdP has been issued, false if the IdP session could not be terminated
     *         (in that case the caller must not send the user back into the SSO flow)
     */
    private boolean logoutFromIdp(HttpServletRequest request, HttpServletResponse response,
                                  OAuth2LoginAuthenticationToken authenticationResult, String postLogoutRedirectUri)
    {
        if (this.logoutHandler == null)
        {
            LOGGER.warn("No AIMS logout handler available - the IdP session is left untouched.");
            return false;
        }

        try
        {
            return this.logoutHandler.handle(request, response, authenticationResult, postLogoutRedirectUri);
        }
        catch (Exception e)
        {
            LOGGER.error("Could not terminate the IdP session of a rejected user: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Initialise the request context and request attributes for further use by some web scripts
     * that require authentication
     *
     * @param request
     * @throws RequestContextException
     */
    private void initRequestContext(HttpServletRequest request, HttpServletResponse response)
        throws RequestContextException
    {
        RequestContext context = ThreadLocalRequestContext.getRequestContext();
        if (context == null)
        {
            ServletRequestContextFactory factory =
                (ServletRequestContextFactory) this.context.getBean("webframework.factory.requestcontext.servlet");
            context = factory.newInstance(new ServletWebRequest(request));
            request.setAttribute(RequestContext.ATTR_REQUEST_CONTEXT, context);
        }

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));
        ServletUtil.setRequest(request);
    }

    /**
     * Initialise the user meta data object and set it into the session and request context (_alf_USER_OBJECT)
     * The user meta data object is used by web scripts that require authentication
     * This is present in the filter for avoiding Basic Authentication prompt for those web scripts,
     * when user access them and is logged out (see https://issues.alfresco.com/jira/browse/APPS-117)
     *
     * @param request
     * @throws UserFactoryException
     */
    private void initUser(HttpServletRequest request) throws UserFactoryException
    {
        RequestContext context = ThreadLocalRequestContext.getRequestContext();
        if (context != null && context.getUser() == null)
        {
            String userEndpointId = (String) context.getAttribute(RequestContext.USER_ENDPOINT);
            UserFactory userFactory = context.getServiceRegistry()
                .getUserFactory();
            User user = userFactory.initialiseUser(context, request, userEndpointId);
            context.setUser(user);
        }
    }

    /**
     * Get an alfTicket using the JWT token from Identity Service
     *
     * @param session HTTP Session
     * @param username username
     * @param accessToken access token
     * @return The alfTicket, or null if the repository did not return one
     * @throws ConnectorServiceException
     * @throws RepositoryAuthorizationException if the repository refused to authorize the user (401 / 403), which
     *         is what happens for a deauthorized or disabled user
     */
    private String getAlfTicket(HttpSession session, String username, String accessToken)
        throws ConnectorServiceException, RepositoryAuthorizationException
    {
        // Info
        if (LOGGER.isInfoEnabled())
        {
            LOGGER.info("Retrieving the Alfresco Ticket from Repository.");
        }

        String alfTicket = null;
        Connector connector = this.connectorService.getConnector(ALFRESCO_API_ENDPOINT_ID, username, session);
        ConnectorContext c = new ConnectorContext(HttpMethod.GET, null, Collections.singletonMap("Authorization", "Bearer " + accessToken));
        c.setContentType("application/json");
        Response r = connector.call("/-default-/public/authentication/versions/1/tickets/-me-?noCache=" + UUID.randomUUID().toString(), c);

        int statusCode = r.getStatus().getCode();
        if (Status.STATUS_UNAUTHORIZED == statusCode || Status.STATUS_FORBIDDEN == statusCode)
        {
            // The IdP authenticated the user but the repository does not authorize him (e.g. deauthorized user).
            throw new RepositoryAuthorizationException(username, statusCode);
        }

        if (Status.STATUS_OK != statusCode)
        {
            if (LOGGER.isErrorEnabled())
            {
                LOGGER.error("Failed to retrieve Alfresco Ticket from Repository.");
            }
        }
        else
        {
            // Parse the alfTicket
            JSONObject json = new JSONObject(r.getText());
            try
            {
                alfTicket = json.getJSONObject("entry")
                    .getString("id");
            }
            catch (JSONException e)
            {
                if (LOGGER.isErrorEnabled())
                {
                    LOGGER.error("Failed to parse Alfresco Ticket from Repository response.");
                }
            }
        }

        return alfTicket;
    }

    /**
     * Raised when the repository refuses to authorize a user that has been successfully authenticated by the
     * Identity Provider - typically a deauthorized or disabled user.
     */
    static class RepositoryAuthorizationException extends RuntimeException
    {
        private static final long serialVersionUID = 1L;

        private final transient String username;
        private final int statusCode;

        RepositoryAuthorizationException(String username, int statusCode)
        {
            super("The repository refused to authorize the user '" + username + "'. Status: " + statusCode);
            this.username = username;
            this.statusCode = statusCode;
        }

        String getUsername()
        {
            return this.username;
        }

        int getStatusCode()
        {
            return this.statusCode;
        }
    }

    private boolean matchesAuthorizationResponse(HttpServletRequest request) {
        MultiValueMap<String, String> params = toMultiMap(request.getParameterMap());
        if (!isAuthorizationResponse(params)) {
            return false;
        } else {
            OAuth2AuthorizationRequest authorizationRequest = this.authorizationRequestRepository
                .loadAuthorizationRequest(request);
            if (authorizationRequest == null) {
                return false;
            } else {
                UriComponents requestUri = UriComponentsBuilder.fromUriString(UrlUtils.buildFullRequestUrl(request)).build();
                UriComponents redirectUri = UriComponentsBuilder.fromUriString(authorizationRequest.getRedirectUri()).build();
                Set<Map.Entry<String, List<String>>> requestUriParameters = new LinkedHashSet(requestUri.getQueryParams().entrySet());
                Set<Map.Entry<String, List<String>>> redirectUriParameters = new LinkedHashSet(redirectUri.getQueryParams().entrySet());
                requestUriParameters.retainAll(redirectUriParameters);
                return Objects.equals(requestUri.getScheme(), redirectUri.getScheme()) &&
                    Objects.equals(requestUri.getUserInfo(), redirectUri.getUserInfo()) &&
                    Objects.equals(requestUri.getHost(), redirectUri.getHost()) &&
                    Objects.equals(requestUri.getPort(), redirectUri.getPort()) &&
                    Objects.equals(requestUri.getPath(), redirectUri.getPath()) &&
                    Objects.equals(requestUriParameters.toString(), redirectUriParameters.toString());
            }
        }
    }

    private void processAuthorizationResponse(HttpServletRequest request, HttpServletResponse response, HttpSession session)
        throws IOException {
        /**
         * Construct Authorization Request & Response
         */
        OAuth2AuthorizationRequest authorizationRequest;
        synchronized (session)
        {
            authorizationRequest = this.authorizationRequestRepository
                .removeAuthorizationRequest(request, response);
        }
        MultiValueMap<String, String> params = toMultiMap(request.getParameterMap());
        String redirectUri = UrlUtils.buildFullRequestUrl(request);
        OAuth2AuthorizationResponse authorizationResponse = convert(params, redirectUri);

        ClientRegistration clientRegistration = this.clientRegistrationRepository.findByRegistrationId(this.clientId);

        /**
         * Prepare Authentication Request to get Authentication Result
         */
        OAuth2LoginAuthenticationToken authenticationRequest = new OAuth2LoginAuthenticationToken(clientRegistration,
            new OAuth2AuthorizationExchange(authorizationRequest,authorizationResponse));
        authenticationRequest.setDetails(this.authenticationDetailsSource.buildDetails(request));
        OAuth2LoginAuthenticationToken authenticationResult;
        try {
            authenticationResult = (OAuth2LoginAuthenticationToken)this.authenticate(authenticationRequest);
        } catch (OAuth2AuthorizationException var16) {
            OAuth2Error error = var16.getError();
            UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromUriString(authorizationRequest
                .getRedirectUri()).queryParam("error", new Object[]{error.getErrorCode()});
            if (!StringUtils.isEmpty(error.getDescription())) {
                uriBuilder.queryParam("error_description", new Object[]{error.getDescription()});
            }
            if (!StringUtils.isEmpty(error.getUri())) {
                uriBuilder.queryParam("error_uri", new Object[]{error.getUri()});
            }
            this.redirectStrategy.sendRedirect(request, response, uriBuilder.build().encode().toString());
            return;
        }

        /**
         * Add Authentication Result in Security Context and save the User
         */
        SecurityContextHolder.clearContext();
        SecurityContextHolder.getContext().setAuthentication(authenticationResult);
        Authentication currentAuthentication = SecurityContextHolder.getContext().getAuthentication();
        String principalName = currentAuthentication != null ? currentAuthentication.getPrincipal().toString() : "anonymousUser";

        OAuth2AuthorizedClient authorizedClient = new OAuth2AuthorizedClient(authenticationResult.getClientRegistration(),
            principalName, authenticationResult.getAccessToken(), authenticationResult.getRefreshToken());
        this.oauth2ClientService.saveAuthorizedClient(authorizedClient, currentAuthentication);

        /**
         * Save the Security Context in Session
         */
        String redirectUrl = authorizationRequest.getRedirectUri();

        /**
         * Retrieve the Cached Page Request before authentication and now after Authentication redirect to the Page.
         */
        SavedRequest savedRequest = this.requestCache.getRequest(request, response);

        /**
         * Retrieve the Cached Page Request before authentication and now after Authentication redirect to the Page.
         */
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            SecurityContextHolder.getContext());

        if (SecurityContextHolder.getContext() != null && !AuthenticationUtil.isAuthenticated(request))
        {
            String failureReason = this.onSuccess(request, response, session, authenticationResult);
            if (failureReason != null)
            {
                // The IdP authenticated the user but the repository rejected him (e.g. deauthorized user).
                // Never let the request fall through: a session that is "authenticated" for Spring Security but
                // has no Share user makes Share render its own login form, bypassing the enforced SSO.
                this.abortLogin(request, response, session, authenticationResult, failureReason);
                return;
            }

            // MNT-23074: Refresh the JSESSIONID on the login transition to prevent session fixation.
            refreshSessionId(request);
        }

        if (savedRequest != null) {
            redirectUrl = savedRequest.getRedirectUrl();
            this.requestCache.removeRequest(request, response);
        }
        this.redirectStrategy.sendRedirect(request, response, Encode.forJava(redirectUrl));
    }

    private void refreshSessionId(HttpServletRequest request)
    {
        try
        {
            request.changeSessionId();
            if (LOGGER.isDebugEnabled())
            {
                LOGGER.debug("Refreshed session id after IdP login");
            }
        }
        catch (IllegalStateException e)
        {
            // No session associated with the request, or it has already been invalidated - nothing to rotate.
            LOGGER.warn("Could not refresh session id after IdP login: " + e.getMessage());
        }
    }

    /**
     * Performs the Authentication based on Authentication Request
     */
    public Authentication authenticate(Authentication authentication) throws AuthenticationException
    {
        OAuth2LoginAuthenticationToken authorizationCodeAuthentication =
            (OAuth2LoginAuthenticationToken) authentication;
        if (!authorizationCodeAuthentication.getAuthorizationExchange()
            .getAuthorizationRequest()
            .getScopes()
            .contains("openid"))
        {
            return null;
        }
        else
        {
            OAuth2AuthorizationRequest authorizationRequest = authorizationCodeAuthentication.getAuthorizationExchange()
                .getAuthorizationRequest();
            OAuth2AuthorizationResponse authorizationResponse =
                authorizationCodeAuthentication.getAuthorizationExchange()
                    .getAuthorizationResponse();
            if (authorizationResponse.statusError())
            {
                throw new OAuth2AuthenticationException(authorizationResponse.getError(),
                                                        authorizationResponse.getError()
                                                            .toString());
            }
            else if (!authorizationResponse.getState()
                .equals(authorizationRequest.getState()))
            {
                OAuth2Error oauth2Error = new OAuth2Error("invalid_state_parameter");
                throw new OAuth2AuthenticationException(oauth2Error, oauth2Error.toString());
            }
            else
            {
                OAuth2AccessTokenResponse accessTokenResponse;
                try
                {
                    accessTokenResponse = this.accessTokenResponseClient.getTokenResponse(
                        new OAuth2AuthorizationCodeGrantRequest(authorizationCodeAuthentication.getClientRegistration(),
                                                                authorizationCodeAuthentication.getAuthorizationExchange()));
                }
                catch (OAuth2AuthorizationException var14)
                {
                    OAuth2Error oauth2Error = var14.getError();
                    throw new OAuth2AuthenticationException(oauth2Error, oauth2Error.toString());
                }

                ClientRegistration clientRegistration = authorizationCodeAuthentication.getClientRegistration();
                Map<String, Object> additionalParameters = accessTokenResponse.getAdditionalParameters();
                if (!additionalParameters.containsKey("id_token"))
                {
                    OAuth2Error invalidIdTokenError = new OAuth2Error("invalid_id_token",
                                                                      "Missing (required) ID Token in Token Response for Client Registration: "
                                                                          + clientRegistration.getRegistrationId(),
                                                                      (String) null);
                    throw new OAuth2AuthenticationException(invalidIdTokenError, invalidIdTokenError.toString());
                }
                else
                {
                    OidcIdToken idToken = this.createOidcToken(clientRegistration, accessTokenResponse);
                    String requestNonce = authorizationRequest.getAttribute("nonce");
                    if (requestNonce != null)
                    {
                        String nonceHash;
                        OAuth2Error oauth2Error;
                        try
                        {
                            nonceHash = createHash(requestNonce);
                        }
                        catch (NoSuchAlgorithmException var13)
                        {
                            oauth2Error = new OAuth2Error("invalid_nonce");
                            throw new OAuth2AuthenticationException(oauth2Error, oauth2Error.toString());
                        }

                        String nonceHashClaim = idToken.getNonce();
                        if (nonceHashClaim == null || !nonceHashClaim.equals(nonceHash))
                        {
                            oauth2Error = new OAuth2Error("invalid_nonce");
                            throw new OAuth2AuthenticationException(oauth2Error, oauth2Error.toString());
                        }
                    }

                    OidcUser oidcUser =
                        this.createOidcUser(clientRegistration, idToken, accessTokenResponse.getAccessToken());
                    Collection<? extends GrantedAuthority> mappedAuthorities =
                        this.authoritiesMapper.mapAuthorities(oidcUser.getAuthorities());
                    OAuth2LoginAuthenticationToken authenticationResult =
                        new OAuth2LoginAuthenticationToken(authorizationCodeAuthentication.getClientRegistration(),
                                                           authorizationCodeAuthentication.getAuthorizationExchange(),
                                                           oidcUser, mappedAuthorities,
                                                           accessTokenResponse.getAccessToken(),
                                                           accessTokenResponse.getRefreshToken());
                    authenticationResult.setDetails(authorizationCodeAuthentication.getDetails());
                    return authenticationResult;
                }
            }
        }
    }

    private OidcIdToken createOidcToken(ClientRegistration clientRegistration,
                                        OAuth2AccessTokenResponse accessTokenResponse)
        throws OAuth2AuthenticationException
    {
        Jwt jwt;
        try
        {
            jwt = validateIdToken(clientRegistration, (String) accessTokenResponse.getAdditionalParameters()
                .get("id_token"));
            // Decoder for OAuth2 Access Token
            validateAccessToken(clientRegistration, accessTokenResponse.getAccessToken());
        }
        catch (JwtException jwtException)
        {
            OAuth2Error invalidIdTokenError =
                new OAuth2Error("invalid_id_token", jwtException.getMessage(), (String) null);
            throw new OAuth2AuthenticationException(invalidIdTokenError, invalidIdTokenError.toString(), jwtException);
        }

        OidcIdToken idToken =
            new OidcIdToken(jwt.getTokenValue(), jwt.getIssuedAt(), jwt.getExpiresAt(), jwt.getClaims());
        return idToken;
    }

    static String createHash(String nonce) throws NoSuchAlgorithmException
    {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(nonce.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(digest);
    }

    private void sendRedirectForAuthorization(HttpServletRequest request, HttpServletResponse response,
                                              OAuth2AuthorizationRequest authorizationRequest) throws IOException
    {
        if (AuthorizationGrantType.AUTHORIZATION_CODE.equals(authorizationRequest.getGrantType()))
        {
            this.authorizationRequestRepository.saveAuthorizationRequest(authorizationRequest, request, response);
        }
        this.authorizationRedirectStrategy.sendRedirect(request, response,
                                                        authorizationRequest.getAuthorizationRequestUri());
    }

    private void unsuccessfulRedirectForAuthorization(HttpServletResponse response) throws IOException
    {
        response.sendError(HttpStatus.INTERNAL_SERVER_ERROR.value(),
                           HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
    }

    /**
     * Redirect to the aims-login page that is not filtered so we can add the fragments to the redirect URL as a query
     * parameter. This will redirect to /share/aims-login?{original query params if present&}redirectUrl={the
     * originalURL that was called, including the query params}.
     *
     * We are keeping the original query params in the URI due to the OAuth2AuthorizationRequest reading at least the
     * action param.
     *
     * The redirectUrl must be fully percent-encoded, otherwise its '&' splits it and only the first query param
     * survives the login.
     *
     * @param request
     * @param response
     * @throws IOException
     */
    private void sendRedirectForPreLogin(HttpServletRequest request, HttpServletResponse response) throws IOException
    {
        String originalQueryString = request.getQueryString();
        String redirectUrl = request.getRequestURL().toString()
                + (originalQueryString != null ? "?".concat(originalQueryString) : "");

        StringBuilder loginUri = new StringBuilder(request.getContextPath()).append(SHARE_AIMS_LOGIN_PAGE).append('?');
        if (StringUtils.hasLength(originalQueryString))
        {
            loginUri.append(encodeComponentPreservingEncodedOctets(originalQueryString, "query")).append('&');
        }
        loginUri.append("redirectUrl=").append(UriUtils.encode(redirectUrl, StandardCharsets.UTF_8));
        response.sendRedirect(Encode.forJava(loginUri.toString()));
    }

    /**
     * Validate that the redirect URL is safe to redirect to (same host and scheme as the request)
     * @param request
     * @param redirectUrl
     * @throws MalformedURLException
     */
    private boolean isRedirectUrlSafe(HttpServletRequest request, String redirectUrl) {
        if (!StringUtils.hasLength(redirectUrl)) {
            return false;
        }

        try {
            URL url = new URL(redirectUrl);
            return url.getHost().equalsIgnoreCase(request.getServerName())
                && url.getProtocol().equalsIgnoreCase(request.getScheme());
        }
        catch (MalformedURLException e) {
            LOGGER.warn("Malformed redirect URL: "+ redirectUrl, e);
            return redirectUrl.startsWith("/share/");
        }
    }

    /**
     * After we have sucessfully authenticated with the IdP, the IDP sent the redirect back to the aims-login page. We
     * need to redirect back to the original URL that was called and include the framents if present
     *
     * @param request
     * @param response
     * @throws IOException
     */
    private void sendRedirectToOriginalTarget(HttpServletRequest request, HttpServletResponse response) throws IOException
    {
        String originalUrl = request.getParameter("redirectUrl");

        // If we don't have redirect URL, redirect to the home page
        if (originalUrl == null || originalUrl.isEmpty())
        {
            this.redirectStrategy.sendRedirect(request, response, "/");
            return;
        }
        // Validate that the redirect URL is safe to redirect to
        if (!isRedirectUrlSafe(request, originalUrl)) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid redirect URL");
            return;
        }

        String originalFragment = request.getParameter("fragment");
        this.redirectStrategy.sendRedirect(request, response,
            buildRedirectUrl(originalUrl, originalFragment));
    }

    private String buildRedirectUrl(String originalUrl, String originalFragment)
    {
        UriComponents source = UriComponentsBuilder.fromUriString(originalUrl).build(false);
        String fragment = originalFragment != null ? originalFragment : source.getFragment();

        UriComponents redirectUri = UriComponentsBuilder.newInstance()
            .scheme(source.getScheme())
            .userInfo(source.getUserInfo())
            .host(source.getHost())
            .port(source.getPort())
            .path(encodeComponentPreservingEncodedOctets(source.getPath(), "path"))
            .query(encodeComponentPreservingEncodedOctets(source.getQuery(), "query"))
            .fragment(encodeComponentPreservingEncodedOctets(fragment, "fragment"))
            .build(true);

        return redirectUri.toUriString();
    }

    private String encodeComponentPreservingEncodedOctets(String value, String component)
    {
        if (!StringUtils.hasLength(value))
        {
            return value;
        }

        EncodedOctetsProtection protection = protectEncodedOctets(value);

        String encodedValue;
        if ("path".equals(component))
        {
            encodedValue = UriUtils.encodePath(protection.protectedValue, StandardCharsets.UTF_8);
        }
        else if ("query".equals(component))
        {
            encodedValue = UriUtils.encodeQuery(protection.protectedValue, StandardCharsets.UTF_8);
        }
        else
        {
            encodedValue = UriUtils.encodeFragment(protection.protectedValue, StandardCharsets.UTF_8);
        }

        return restoreEncodedOctets(encodedValue, protection);
    }

    private EncodedOctetsProtection protectEncodedOctets(String value)
    {
        List<String> encodedOctets = new ArrayList<>();
        String markerPrefix = nextMarkerPrefix(value);
        Matcher matcher = ENCODED_OCTET_PATTERN.matcher(value);
        StringBuffer protectedValue = new StringBuffer();
        while (matcher.find())
        {
            int tokenIndex = encodedOctets.size();
            encodedOctets.add(matcher.group());
            matcher.appendReplacement(protectedValue,
                Matcher.quoteReplacement(markerPrefix + tokenIndex + "__"));
        }
        matcher.appendTail(protectedValue);
        Pattern tokenPattern = Pattern.compile(Pattern.quote(markerPrefix) + "(\\d+)__");
        return new EncodedOctetsProtection(protectedValue.toString(), encodedOctets, tokenPattern);
    }

    private String restoreEncodedOctets(String value, EncodedOctetsProtection protection)
    {
        Matcher matcher = protection.tokenPattern.matcher(value);
        StringBuffer restoredValue = new StringBuffer();
        while (matcher.find())
        {
            int tokenIndex = Integer.parseInt(matcher.group(1));
            matcher.appendReplacement(restoredValue,
                Matcher.quoteReplacement(protection.encodedOctets.get(tokenIndex)));
        }
        matcher.appendTail(restoredValue);
        return restoredValue.toString();
    }

    private String nextMarkerPrefix(String value)
    {
        String prefix;
        do
        {
            prefix = "__AIMS_OCTET_" + UUID.randomUUID().toString().replace("-", "") + "_";
        }
        while (value.contains(prefix));
        return prefix;
    }

    private static class EncodedOctetsProtection
    {
        private final String protectedValue;
        private final List<String> encodedOctets;
        private final Pattern tokenPattern;

        private EncodedOctetsProtection(String protectedValue, List<String> encodedOctets, Pattern tokenPattern)
        {
            this.protectedValue = protectedValue;
            this.encodedOctets = encodedOctets;
            this.tokenPattern = tokenPattern;
        }
    }

    private void refreshToken(SecurityContext attribute, HttpSession session)
    {
        OAuth2LoginAuthenticationToken oAuth2LoginAuthenticationToken =
            (OAuth2LoginAuthenticationToken) attribute.getAuthentication();

        String username = oAuth2LoginAuthenticationToken.getName();
        Object userLock = userLocks.computeIfAbsent(username, k -> new Object());

        synchronized (userLock)
        {
            /**
             * do something to get new access token
             */
            ClientRegistration clientRegistration = oAuth2LoginAuthenticationToken.getClientRegistration();
            /**
             * Call Auth server token endpoint to refresh token.
             */
            OAuth2RefreshTokenGrantRequest refreshTokenGrantRequest =
                new OAuth2RefreshTokenGrantRequest(clientRegistration, oAuth2LoginAuthenticationToken.getAccessToken(),
                                                oAuth2LoginAuthenticationToken.getRefreshToken());
            OAuth2AccessTokenResponse accessTokenResponse =
                this.refreshTokenResponseClient.getTokenResponse(refreshTokenGrantRequest);
            /**
             * Convert id_token to OidcToken.
             */
            OidcIdToken idToken = createOidcToken(clientRegistration, accessTokenResponse);
            /**
             * Build the OIDC user from the refreshed tokens.
             */
            OidcUser oidcUser =
                this.createOidcUser(clientRegistration, idToken, accessTokenResponse.getAccessToken());

            /**
             * Create new authentication(OAuth2LoginAuthenticationToken).
             */
            Collection<? extends GrantedAuthority> mappedAuthorities =
                this.authoritiesMapper.mapAuthorities(oidcUser.getAuthorities());
            OAuth2LoginAuthenticationToken authenticationResult = new OAuth2LoginAuthenticationToken(clientRegistration,
                                                                                                    oAuth2LoginAuthenticationToken.getAuthorizationExchange(),
                                                                                                    oidcUser,
                                                                                                    mappedAuthorities,
                                                                                                    accessTokenResponse.getAccessToken(),
                                                                                                    accessTokenResponse.getRefreshToken());
            authenticationResult.setDetails(oAuth2LoginAuthenticationToken.getDetails());
            /**
             * Update access_token and refresh_token by saving new authorized client.
             */
            OAuth2AuthorizedClient updatedAuthorizedClient =
                new OAuth2AuthorizedClient(clientRegistration, oAuth2LoginAuthenticationToken.getName(),
                                        accessTokenResponse.getAccessToken(), accessTokenResponse.getRefreshToken());
            this.oauth2ClientService.saveAuthorizedClient(updatedAuthorizedClient, authenticationResult);
            /**
             * Set new authentication in SecurityContextHolder.
             */
            attribute.setAuthentication(authenticationResult);
            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, attribute);
        }
    }

    private OAuth2TokenValidator<Jwt> createCustomValidator(ProviderDetails providerDetails)
    {
        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(new JwtTimestampValidator(Duration.of(0, ChronoUnit.MILLIS)));
        validators.add(new JwtIssuerValidator((String) providerDetails.getConfigurationMetadata().get(ACCESS_TOKEN_ISSUER.getValue())));

        if (!StringUtils.isEmpty(this.audience))
        {
            validators.add(new JwtAudienceValidator(this.audience));
        }
        return new DelegatingOAuth2TokenValidator<>(validators);
    }

    static class JwtAudienceValidator implements OAuth2TokenValidator<Jwt>
    {
        private final String configuredAudience;

        public JwtAudienceValidator(String configuredAudience)
        {
            this.configuredAudience = configuredAudience;
        }

        @Override
        public OAuth2TokenValidatorResult validate(Jwt token)
        {
            requireNonNull(token, "token cannot be null");
            final Object audience = token.getClaim(JwtClaimNames.AUD);
            if (audience != null)
            {
                if (audience instanceof List && ((List<String>) audience).contains(configuredAudience))
                {
                    return OAuth2TokenValidatorResult.success();
                }
                if (audience instanceof String && audience.equals(configuredAudience))
                {
                    return OAuth2TokenValidatorResult.success();
                }
            }

            final OAuth2Error error = new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
                                                      "The aud claim is not valid. Expected configured audience `%s` not found.".formatted(
                                                          configuredAudience),
                                                      "https://tools.ietf.org/html/rfc6750#section-3.1");
            return OAuth2TokenValidatorResult.failure(error);
        }
    }

    static class JwtIssuerValidator implements OAuth2TokenValidator<Jwt>
    {
        private final String requiredIssuer;

        public JwtIssuerValidator(String issuer)
        {
            this.requiredIssuer = requireNonNull(issuer, "issuer cannot be null");
        }

        @Override
        public OAuth2TokenValidatorResult validate(Jwt token)
        {
            requireNonNull(token, "token cannot be null");
            final Object issuer = token.getClaim(JwtClaimNames.ISS);
            if (issuer != null && requiredIssuer.equals(issuer.toString()))
            {
                return OAuth2TokenValidatorResult.success();
            }

            final OAuth2Error error = new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
                                                      "The iss claim is not valid. Expected `%s` but got `%s`.".formatted(
                                                          requiredIssuer, issuer),
                                                      "https://tools.ietf.org/html/rfc6750#section-3.1");
            return OAuth2TokenValidatorResult.failure(error);
        }
    }

    /**
     * Verify the Access Token signature and validate its timestamp, issuer and, when configured,
     * its audience.
     *
     * @param clientRegistration the OIDC client registration
     * @param oAuth2AccessToken  the Access Token returned by the Identity Provider
     * @return the decoded Access Token
     * @throws JwtException if the token cannot be decoded or fails validation
     */
    private Jwt validateAccessToken(ClientRegistration clientRegistration, OAuth2AccessToken oAuth2AccessToken)
        throws JwtException
    {
        NimbusJwtDecoder jwtDecoder = getAccessTokenJwtDecoder(clientRegistration);
        return jwtDecoder.decode(oAuth2AccessToken.getTokenValue());
    }

    /**
     * Verify the ID Token signature and validate its timestamp and the OpenID Connect claims
     * required for the client registration.
     *
     * @param clientRegistration the OIDC client registration
     * @param idToken            the raw ID Token returned by the Identity Provider
     * @return the decoded ID Token
     * @throws JwtException if the token cannot be decoded or fails validation
     */
    private Jwt validateIdToken(ClientRegistration clientRegistration, String idToken) throws JwtException
    {
       NimbusJwtDecoder jwtDecoder = getIdTokenJwtDecoder(clientRegistration);
        return jwtDecoder.decode(idToken);
    }

    /**
     * Build the OIDC user from the ID Token. Some Identity Providers do not include the principal
     * claim in the ID Token, so it is read from the UserInfo endpoint instead when it is missing.
     *
     * @param clientRegistration the OIDC client registration
     * @param idToken            the validated ID Token
     * @param accessToken        the access token used to call the UserInfo endpoint if required
     * @return the OIDC user holding the principal attribute
     */
    private OidcUser createOidcUser(ClientRegistration clientRegistration, OidcIdToken idToken,
                                    OAuth2AccessToken accessToken)
    {
        String userNameAttributeName = clientRegistration.getProviderDetails()
            .getUserInfoEndpoint()
            .getUserNameAttributeName();

        if (idToken.getClaim(userNameAttributeName) != null)
        {
            return new DefaultOidcUser(Collections.emptyList(), idToken, userNameAttributeName);
        }

        if (LOGGER.isDebugEnabled())
        {
            LOGGER.debug("Claim '" + userNameAttributeName
                             + "' is not present in the ID Token, retrieving it from the UserInfo endpoint.");
        }
        try
        {
            return this.userService.loadUser(new OidcUserRequest(clientRegistration, accessToken, idToken));
        }
        catch (OAuth2AuthenticationException exception)
        {
            LOGGER.error("Failed to load OIDC user from the UserInfo endpoint. Error code: "
                             + exception.getError().getErrorCode());
            throw exception;
        }
    }

    /**
     * Return the Access Token decoder for the given client registration, building and caching it on
     * first use so the JWKS endpoint is not fetched again on every login or token refresh.
     *
     * @param clientRegistration the OIDC client registration
     * @return the cached Access Token decoder
     */
    private NimbusJwtDecoder getAccessTokenJwtDecoder(ClientRegistration clientRegistration)
    {
        return this.accessTokenJwtDecoderCache.computeIfAbsent(clientRegistration.getRegistrationId(), id -> {
            NimbusJwtDecoder jwtDecoder = buildJwtDecoder(clientRegistration);
            jwtDecoder.setJwtValidator(createCustomValidator(clientRegistration.getProviderDetails()));
            jwtDecoder.setClaimSetConverter(
                new ClaimTypeConverter(OidcIdTokenDecoderFactory.createDefaultClaimTypeConverters()));
            return jwtDecoder;
        });
    }

    /**
     * Return the ID Token decoder for the given client registration, building and caching it on
     * first use. A dedicated decoder is kept for ID Tokens because they are validated with the
     * OpenID Connect validators rather than the Access Token ones.
     *
     * @param clientRegistration the OIDC client registration
     * @return the cached ID Token decoder
     */
    private NimbusJwtDecoder getIdTokenJwtDecoder(ClientRegistration clientRegistration)
    {
        return this.idTokenJwtDecoderCache.computeIfAbsent(clientRegistration.getRegistrationId(), id -> {
            NimbusJwtDecoder jwtDecoder = buildJwtDecoder(clientRegistration);
            jwtDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(),
                                                                           new OidcIdTokenValidator(clientRegistration)));
            jwtDecoder.setClaimSetConverter(
                new ClaimTypeConverter(OidcIdTokenDecoderFactory.createDefaultClaimTypeConverters()));
            return jwtDecoder;
        });
    }

    /**
     * Build a {@link NimbusJwtDecoder} that accepts every configured JWS signature algorithm, so a
     * new algorithm can be supported by changing the {@code aims.signatureAlgorithms} property only.
     *
     * @param clientRegistration the OIDC client registration (provides the JWKS URI)
     * @return a decoder configured with the resolved signature algorithms
     */
    private NimbusJwtDecoder buildJwtDecoder(ClientRegistration clientRegistration)
    {
        if (LOGGER.isDebugEnabled())
        {
            LOGGER.debug("Building JWT decoder with algorithms: " + this.signatureAlgorithms);
        }
        return NimbusJwtDecoder
            .withJwkSetUri(clientRegistration.getProviderDetails().getJwkSetUri())
            .jwsAlgorithms(algorithms -> algorithms.addAll(this.signatureAlgorithms))
            .build();
    }

    /**
     * Convert the configured algorithm names into {@link SignatureAlgorithm} values. Unknown names
     * are ignored with a warning, and RS256 is used when no valid algorithm is configured.
     *
     * @param configuredAlgorithms algorithm names from configuration (e.g. {@code [RS256, PS256]})
     * @return the resolved set of signature algorithms
     */
    private Set<SignatureAlgorithm> resolveSignatureAlgorithms(Set<String> configuredAlgorithms)
    {
        Set<SignatureAlgorithm> resolved = new LinkedHashSet<>();
        if (configuredAlgorithms != null)
        {
            for (String name : configuredAlgorithms)
            {
                SignatureAlgorithm algorithm = SignatureAlgorithm.from(name);
                if (algorithm != null)
                {
                    resolved.add(algorithm);
                }
                else if (LOGGER.isWarnEnabled())
                {
                    LOGGER.warn("Ignoring unknown AIMS JWS signature algorithm: " + name);
                }
            }
        }

        if (resolved.isEmpty())
        {
            LOGGER.warn("No valid AIMS JWS signature algorithm configured; defaulting to RS256.");
            resolved.add(SignatureAlgorithm.RS256);
        }
        return resolved;
    }

    private static boolean isAuthTokenExpired(Instant authTokenExpiration)
    {
        return Instant.now()
            .compareTo(authTokenExpiration) >= 0;
    }
}

