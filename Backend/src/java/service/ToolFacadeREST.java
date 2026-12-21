package service;

import authn.RESTRequestFilter;
import authn.Secured;
import java.util.Date;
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
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.UriInfo;
import model.entities.Customer;
import model.entities.Tool;

@Stateless
@Path("tool")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ToolFacadeREST extends AbstractFacade<Tool> {

    @PersistenceContext(unitName = "Homework1PU")
    private EntityManager em;

    public ToolFacadeREST() {
        super(Tool.class);
    }

    /** GET /tool?author=&language= : all tools by name, filtered in the database. */
    @GET
    public List<Tool> list(@QueryParam("author") String author,
            @QueryParam("language") String language) {
        StringBuilder jpql = new StringBuilder("SELECT t FROM Tool t WHERE 1 = 1");
        if (author != null) {
            jpql.append(" AND t.author.credentials.username = :author");
        }
        if (language != null) {
            jpql.append(" AND t.language = :language");
        }
        jpql.append(" ORDER BY t.name");

        TypedQuery<Tool> query = em.createQuery(jpql.toString(), Tool.class);
        if (author != null) {
            query.setParameter("author", author);
        }
        if (language != null) {
            query.setParameter("language", language);
        }
        return query.getResultList().stream()
                .map(t -> t.isPrivate() ? summary(t) : t)
                .collect(Collectors.toList());
    }

    /** GET /tool/{id} : private tools require authentication. */
    @GET
    @Path("{id}")
    public Response find(@PathParam("id") Long id,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        Tool tool = super.find(id);
        if (tool == null) {
            return Response.status(Status.NOT_FOUND).build();
        }
        if (tool.isPrivate() && !isAuthenticated(authorization)) {
            return RESTRequestFilter.unauthorized();
        }
        return Response.ok(tool).build();
    }

    /** POST /tool : expects author as {"id": n}; language defaults to python. */
    @POST
    @Secured
    public Response createTool(Tool tool, @Context UriInfo uriInfo,
            @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        if (tool == null || PromptFacadeREST.isBlank(tool.getName())
                || PromptFacadeREST.isBlank(tool.getCode())) {
            return PromptFacadeREST.badRequest("name and code are required");
        }
        Customer author = tool.getAuthor() == null || tool.getAuthor().getId() == null
                ? null : em.find(Customer.class, tool.getAuthor().getId());
        if (author == null) {
            return PromptFacadeREST.badRequest("author does not exist");
        }
        String username = authenticatedUsername(authorization);
        if (username == null || !username.equals(author.getUsername())) {
            return PromptFacadeREST.forbiddenAuthor();
        }

        tool.setId(null);
        tool.setCreationDate(new Date());
        tool.setAuthor(author);
        if (PromptFacadeREST.isBlank(tool.getLanguage())) {
            tool.setLanguage("python");
        }
        super.create(tool);

        return Response.created(uriInfo.getAbsolutePathBuilder().path(tool.getId().toString()).build())
                .entity(Map.of("id", tool.getId()))
                .build();
    }

    /** What a private tool shows in listings: id, name, author and language. */
    static Tool summary(Tool tool) {
        Tool summary = new Tool();
        summary.setId(tool.getId());
        summary.setName(tool.getName());
        summary.setAuthor(tool.getAuthor());
        summary.setLanguage(tool.getLanguage());
        summary.setPrivate(true);
        return summary;
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }
}
