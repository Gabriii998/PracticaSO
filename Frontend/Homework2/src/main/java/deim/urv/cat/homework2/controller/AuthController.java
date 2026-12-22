package deim.urv.cat.homework2.controller;

import deim.urv.cat.homework2.client.AuthRestClient;
import deim.urv.cat.homework2.client.BackendUnavailableException;
import deim.urv.cat.homework2.model.CustomerDTO;
import deim.urv.cat.homework2.session.UserSession;
import deim.urv.cat.homework2.util.ReturnUrlValidator;
import jakarta.inject.Inject;
import jakarta.mvc.Controller;
import jakarta.mvc.Models;
import jakarta.mvc.security.CsrfProtected;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.ws.rs.FormParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Login and logout. */
@Controller
@Path("/")
public class AuthController {

    static final String PRIVATE_NOTICE =
            "This prompt / tool is private. Log in is required to access the content.";
    static final String BAD_CREDENTIALS = "Invalid username or password.";
    static final String UNAVAILABLE = "Login is not available right now. Please try again later.";

    @Inject AuthRestClient auth;
    @Inject UserSession userSession;
    @Inject Models models;
    @Inject Logger log;

    @GET
    @Path("login")
    @Produces("text/html; charset=UTF-8")
    public String loginForm(@QueryParam("reason") String reason,
            @QueryParam("returnUrl") String returnUrl) {
        if (userSession.isAuthenticated()) {
            return "redirect:" + ReturnUrlValidator.DEFAULT_URL;
        }
        // Only known reason codes select a message; the value is never shown.
        if ("private".equals(reason)) {
            models.put("infoMessage", PRIVATE_NOTICE);
        }
        keepReturnUrl(returnUrl);
        return "login.jsp";
    }

    @POST
    @Path("login")
    @CsrfProtected
    @Produces("text/html; charset=UTF-8")
    public String login(@FormParam("username") String username,
            @FormParam("password") String password,
            @FormParam("returnUrl") String returnUrl,
            @Context HttpServletRequest request) {
        // A ':' cannot be part of a Basic username: it would move into the password.
        if (isBlank(username) || isBlank(password) || username.indexOf(':') >= 0) {
            return rejected(BAD_CREDENTIALS, username, returnUrl);
        }
        Optional<CustomerDTO> customer;
        try {
            customer = auth.authenticate(username, password);
        } catch (BackendUnavailableException e) {
            log.log(Level.WARNING, "Login not available", e);
            return rejected(UNAVAILABLE, username, returnUrl);
        }
        if (!customer.isPresent()) {
            return rejected(BAD_CREDENTIALS, username, returnUrl);
        }
        // A new session id, so an id planted before the login is worthless.
        request.getSession();
        request.changeSessionId();
        userSession.login(customer.get().getId(), customer.get().getUsername(),
                AuthRestClient.basicHeader(username, password));
        return "redirect:" + ReturnUrlValidator.sanitize(returnUrl);
    }

    @POST
    @Path("logout")
    @CsrfProtected
    public String logout(@Context HttpServletRequest request) {
        userSession.logout();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return "redirect:" + ReturnUrlValidator.DEFAULT_URL;
    }

    private String rejected(String message, String username, String returnUrl) {
        models.put("errorMessage", message);
        models.put("username", username);
        keepReturnUrl(returnUrl);
        return "login.jsp";
    }

    private void keepReturnUrl(String returnUrl) {
        if (returnUrl != null) {
            models.put("returnUrl", ReturnUrlValidator.sanitize(returnUrl));
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
