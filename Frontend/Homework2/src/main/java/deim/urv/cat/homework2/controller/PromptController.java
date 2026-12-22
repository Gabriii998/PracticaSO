package deim.urv.cat.homework2.controller;

import deim.urv.cat.homework2.client.BackendUnavailableException;
import deim.urv.cat.homework2.client.PromptAccessResult;
import deim.urv.cat.homework2.client.PromptRestClient;
import deim.urv.cat.homework2.model.CatalogPageDTO;
import deim.urv.cat.homework2.session.UserSession;
import jakarta.inject.Inject;
import jakarta.mvc.Controller;
import jakarta.mvc.Models;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Collections;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Public prompt catalog and access to one prompt. */
@Controller
@Path("prompts")
public class PromptController {

    static final int PAGE_SIZE = 9;

    @Inject PromptRestClient prompts;
    @Inject Models models;
    @Inject UserSession userSession;
    @Inject Logger log;

    @GET
    @Produces("text/html; charset=UTF-8")
    public String catalog(@QueryParam("author") String author, @QueryParam("tag") String tag,
            @QueryParam("page") String rawPage) {
        String selectedAuthor = trimToNull(author);
        String selectedTag = trimToNull(tag);
        models.put("selectedAuthor", selectedAuthor);
        models.put("selectedTag", selectedTag);
        models.put("availableTags", Collections.emptyList());
        try {
            CatalogPageDTO page = prompts.findPrompts(selectedAuthor, selectedTag, parsePage(rawPage), PAGE_SIZE);
            models.put("catalogPage", page);
            models.put("availableTags", prompts.findAllTags());
        } catch (BackendUnavailableException e) {
            log.log(Level.WARNING, "Catalog not available", e);
            models.put("errorMessage", "The catalog is not available right now. Please try again later.");
        }
        return "prompts.jsp";
    }

    @GET
    @Path("{id}")
    @Produces("text/html; charset=UTF-8")
    public Response show(@PathParam("id") String rawId) {
        Long id = parseId(rawId);
        if (id == null) {
            return message(Response.Status.NOT_FOUND, "Prompt not found.");
        }
        PromptAccessResult result;
        // Read once: another request may log in or out while the Backend answers.
        String authorization = userSession.getAuthorizationHeader();
        try {
            result = prompts.findPromptById(id, authorization);
        } catch (BackendUnavailableException e) {
            log.log(Level.WARNING, "Prompt not available", e);
            return message(Response.Status.SERVICE_UNAVAILABLE,
                    "The prompt is not available right now. Please try again later.");
        }
        switch (result.getStatus()) {
            case FOUND:
                models.put("prompt", result.getPrompt());
                return Response.ok("prompt-detail-placeholder.jsp").build();
            case UNAUTHORIZED:
                // Stored credentials the Backend no longer accepts are dropped,
                // otherwise GET /login would bounce back to the catalog.
                userSession.logoutIf(authorization);
                return Response.ok("redirect:/login?reason=private&returnUrl=" + encode("/prompts/" + id))
                        .build();
            default:
                return message(Response.Status.NOT_FOUND, "Prompt not found.");
        }
    }

    private Response message(Response.Status status, String text) {
        models.put("errorMessage", text);
        return Response.status(status).entity("prompt-message.jsp").build();
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A positive id written with digits only, or null. */
    static Long parseId(String rawId) {
        if (rawId == null || !rawId.matches("[0-9]+")) {
            return null;
        }
        try {
            long id = Long.parseLong(rawId);
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Anything that is not a positive number is page 1. */
    static int parsePage(String rawPage) {
        if (rawPage == null) {
            return 1;
        }
        try {
            return Math.max(1, Integer.parseInt(rawPage.trim()));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    static String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
