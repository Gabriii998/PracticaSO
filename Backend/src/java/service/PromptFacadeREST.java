package service;

import authn.RESTRequestFilter;
import authn.Secured;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.GenericEntity;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.UriInfo;
import model.entities.Customer;
import model.entities.Prompt;
import model.entities.Tag;
import model.entities.Tool;

@Stateless
@Path("prompt")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PromptFacadeREST extends AbstractFacade<Prompt> {

    @PersistenceContext(unitName = "Homework1PU")
    private EntityManager em;

    public PromptFacadeREST() {
        super(Prompt.class);
    }

    private static final int DEFAULT_PAGE_SIZE = 9;
    private static final int MAX_PAGE_SIZE = 50;

    /**
     * GET /prompt?author=&tag=[&page=&size=] : prompts by title, filtered in the
     * database. Without page and size the whole list is returned. With either
     * one, only that page is returned, X-Total-Count carries the number of
     * matches.
     */
    @GET
    public Response search(@QueryParam("author") String author, @QueryParam("tag") String tag,
            @QueryParam("page") String page, @QueryParam("size") String size) {
        if (page == null && size == null) {
            return listResponse(list(author, tag)).build();
        }
        Integer pageNumber = positiveInt(page, 1);
        Integer pageSize = positiveInt(size, DEFAULT_PAGE_SIZE);
        if (pageNumber == null || pageSize == null || pageSize > MAX_PAGE_SIZE) {
            return badRequest("page must be at least 1 and size between 1 and " + MAX_PAGE_SIZE);
        }

        long total = bind(em.createQuery("SELECT COUNT(p) FROM Prompt p" + filter(author, tag), Long.class),
                author, tag).getSingleResult();
        long offset = (pageNumber - 1L) * pageSize;
        List<Prompt> items = new ArrayList<>();
        if (offset < total) {
            items = select(author, tag)
                    .setFirstResult((int) offset)
                    .setMaxResults(pageSize)
                    .getResultList().stream()
                    .map(p -> p.isPrivate() ? summary(p) : p)
                    .collect(Collectors.toList());
        }
        return listResponse(items).header("X-Total-Count", total).build();
    }

    /** The unpaginated listing of GET /prompt. */
    public List<Prompt> list(String author, String tag) {
        return select(author, tag).getResultList().stream()
                .map(p -> p.isPrivate() ? summary(p) : p)
                .collect(Collectors.toList());
    }

    /**
     * GET /prompt/tags : distinct tags of the public prompts, alphabetically.
     * Private prompts are left out for the same reason as in the tag filter.
     */
    @GET
    @Path("tags")
    public List<String> usedTags() {
        return em.createQuery("SELECT DISTINCT t.code FROM Prompt p JOIN p.tagEntities t"
                + " WHERE p.isPrivate = false ORDER BY t.code", String.class)
                .getResultList();
    }

    // The id breaks ties so that equal titles cannot move between pages.
    private TypedQuery<Prompt> select(String author, String tag) {
        return bind(em.createQuery("SELECT p FROM Prompt p" + filter(author, tag) + " ORDER BY p.title, p.id",
                Prompt.class), author, tag);
    }

    /**
     * JOIN and WHERE shared by the listing and its count. The tag filter only
     * matches public prompts: a private prompt is listed without its tags, so
     * matching it would reveal them (see project.md).
     */
    private static String filter(String author, String tag) {
        StringBuilder jpql = new StringBuilder();
        if (tag != null) {
            jpql.append(" JOIN p.tagEntities t");
        }
        jpql.append(" WHERE 1 = 1");
        if (tag != null) {
            jpql.append(" AND p.isPrivate = false");
        }
        if (author != null) {
            jpql.append(" AND p.author.credentials.username = :author");
        }
        if (tag != null) {
            jpql.append(" AND t.code = :tag");
        }
        return jpql.toString();
    }

    private static <T> TypedQuery<T> bind(TypedQuery<T> query, String author, String tag) {
        if (author != null) {
            query.setParameter("author", author);
        }
        if (tag != null) {
            query.setParameter("tag", tag);
        }
        return query;
    }

    private static Response.ResponseBuilder listResponse(List<Prompt> prompts) {
        return Response.ok(new GenericEntity<List<Prompt>>(prompts) {
        });
    }

    /** The value, the fallback when absent, or null when it is not a positive integer. */
    private static Integer positiveInt(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            int number = Integer.parseInt(value);
            return number >= 1 ? number : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** GET /prompt/{id} : private prompts require authentication. */
    @GET
    @Path("{id}")
    public Response find(@PathParam("id") Long id,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        Prompt prompt = super.find(id);
        if (prompt == null) {
            return Response.status(Status.NOT_FOUND).build();
        }
        if (prompt.isPrivate() && !isAuthenticated(authorization)) {
            return RESTRequestFilter.unauthorized();
        }
        return Response.ok(prompt).build();
    }

    /** POST /prompt : expects author as {"id": n} and tools as [{"id": n}, ...]. */
    @POST
    @Secured
    public Response createPrompt(Prompt prompt, @Context UriInfo uriInfo,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        if (prompt == null || isBlank(prompt.getTitle()) || isBlank(prompt.getTemplate())) {
            return badRequest("title and template are required");
        }
        Customer author = prompt.getAuthor() == null || prompt.getAuthor().getId() == null
                ? null : em.find(Customer.class, prompt.getAuthor().getId());
        if (author == null) {
            return badRequest("author does not exist");
        }
        String username = authenticatedUsername(authorization);
        if (username == null || !username.equals(author.getUsername())) {
            return forbiddenAuthor();
        }
        List<Long> toolIds = new ArrayList<>();
        if (prompt.getTools() != null) {
            for (Tool tool : prompt.getTools()) {
                toolIds.add(tool.getId());
            }
        }
        List<Tool> tools = findTools(toolIds);
        if (tools == null) {
            return badRequest("some tool does not exist");
        }

        List<Tag> tags = findTags(prompt.getTags());
        if (tags == null) {
            return badRequest("some tag does not exist");
        }

        prompt.setId(null);
        prompt.setTagEntities(tags);
        prompt.setCreationDate(new Date());
        prompt.setAuthor(author);
        prompt.setTools(tools);
        super.create(prompt);

        return Response.created(uriInfo.getAbsolutePathBuilder().path(prompt.getId().toString()).build())
                .entity(Map.of("id", prompt.getId()))
                .build();
    }

    /** GET /prompt/{id}/tools : 204 when the prompt has no tools. */
    @GET
    @Path("{id}/tools")
    public Response tools(@PathParam("id") Long id,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        Prompt prompt = super.find(id);
        if (prompt == null) {
            return Response.status(Status.NOT_FOUND).build();
        }
        boolean authenticated = isAuthenticated(authorization);
        if (prompt.isPrivate() && !authenticated) {
            return RESTRequestFilter.unauthorized();
        }
        if (prompt.getTools().isEmpty()) {
            return Response.noContent().build();
        }
        List<Tool> tools = prompt.getTools().stream()
                .map(t -> t.isPrivate() && !authenticated ? ToolFacadeREST.summary(t) : t)
                .collect(Collectors.toList());
        return Response.ok(tools).build();
    }

    /**
     * PUT /prompt/{id}/tools : body is the list of tool ids, e.g. [1, 3].
     * Only the author may relink a private prompt (403 otherwise).
     */
    @PUT
    @Secured
    @Path("{id}/tools")
    public Response setTools(@PathParam("id") Long id, List<Long> toolIds,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        Prompt prompt = super.find(id);
        if (prompt == null) {
            return Response.status(Status.NOT_FOUND).build();
        }
        if (prompt.isPrivate()) {
            String username = authenticatedUsername(authorization);
            if (username == null || !username.equals(prompt.getAuthor().getUsername())) {
                return Response.status(Status.FORBIDDEN)
                        .entity(Map.of("error", "only the author can change the tools of a private prompt")).build();
            }
        }
        List<Tool> tools = toolIds == null ? null : findTools(toolIds);
        if (tools == null) {
            return badRequest("some tool does not exist");
        }
        prompt.setTools(tools); // managed entity: saved when the transaction commits
        return Response.noContent().build();
    }

    /** Returns the managed tools for the ids, or null if any id is unknown. */
    private List<Tool> findTools(List<Long> ids) {
        List<Tool> tools = new ArrayList<>();
        for (Long toolId : ids) {
            Tool tool = toolId == null ? null : em.find(Tool.class, toolId);
            if (tool == null) {
                return null;
            }
            tools.add(tool);
        }
        return tools;
    }

    /**
     * Returns the managed catalog tags for the requested codes (duplicates are
     * collapsed), or null if any code is blank or not in the catalog.
     */
    private List<Tag> findTags(List<String> codes) {
        List<Tag> tags = new ArrayList<>();
        if (codes == null) {
            return tags;
        }
        for (String code : new LinkedHashSet<>(codes)) {
            List<Tag> found = isBlank(code) ? new ArrayList<>() : em
                    .createQuery("SELECT t FROM Tag t WHERE t.code = :code", Tag.class)
                    .setParameter("code", code)
                    .getResultList();
            if (found.isEmpty()) {
                return null;
            }
            tags.add(found.get(0));
        }
        return tags;
    }

    /** What a private prompt shows in listings: id, title, author, creation date and the flag. */
    private static Prompt summary(Prompt prompt) {
        Prompt summary = new Prompt();
        summary.setId(prompt.getId());
        summary.setTitle(prompt.getTitle());
        summary.setAuthor(prompt.getAuthor());
        summary.setCreationDate(prompt.getCreationDate());
        summary.setPrivate(true);
        summary.markPrivate();
        return summary;
    }

    static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /** 403 for POSTs whose body author is not the authenticated user (author impersonation). */
    static Response forbiddenAuthor() {
        return Response.status(Status.FORBIDDEN)
                .entity(Map.of("error", "author does not match the authenticated user")).build();
    }

    static Response badRequest(String message) {
        return Response.status(Status.BAD_REQUEST).entity(Map.of("error", message)).build();
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }
}
