package service;

import authn.RESTRequestFilter;
import authn.Secured;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import model.entities.Customer;

@Stateless
@Path("customer")
@Produces(MediaType.APPLICATION_JSON)
public class CustomerFacadeREST extends AbstractFacade<Customer> {

    @PersistenceContext(unitName = "Homework1PU")
    private EntityManager em;

    public CustomerFacadeREST() {
        super(Customer.class);
    }

    /** GET /customer : the password is never serialized (see Customer). */
    @GET
    @Override
    public List<Customer> findAll() {
        return super.findAll();
    }

    /**
     * GET /customer/me : the customer behind the Basic credentials, which the
     * frontend uses to verify a login. The literal path wins over {id}.
     */
    @GET
    @Path("me")
    @Secured
    public Response findMe(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        // The filter splits "user:password" more leniently (it drops anything
        // after a second ':'), so the credentials are checked again in full.
        String username = authenticatedUsername(authorization);
        if (username == null) {
            return RESTRequestFilter.unauthorized();
        }
        List<Customer> found = em.createQuery(
                "SELECT c FROM Customer c WHERE c.credentials.username = :username", Customer.class)
                .setParameter("username", username)
                .getResultList();
        if (found.isEmpty()) {
            return Response.status(Status.NOT_FOUND).build();
        }
        return Response.ok(found.get(0)).build();
    }

    /** GET /customer/{id} : customer data plus HATEOAS links to their last prompt and tool. */
    @GET
    @Path("{id}")
    public Response find(@PathParam("id") Long id) {
        Customer customer = super.find(id);
        if (customer == null) {
            return Response.status(Status.NOT_FOUND).build();
        }
        Map<String, Object> links = new LinkedHashMap<>();
        addLink(links, "last-prompt-added", "Prompt", "/prompt/", id);
        addLink(links, "last-tool-added", "Tool", "/tool/", id);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", customer.getId());
        body.put("name", customer.getName());
        body.put("email", customer.getEmail());
        body.put("username", customer.getUsername());
        body.put("_links", links);
        return Response.ok(body).build();
    }

    /** Ids come from a sequence, so the highest id is the last one added. */
    private void addLink(Map<String, Object> links, String rel, String entity, String path, Long authorId) {
        Long lastId = em.createQuery(
                "SELECT MAX(e.id) FROM " + entity + " e WHERE e.author.id = :author", Long.class)
                .setParameter("author", authorId)
                .getSingleResult();
        if (lastId != null) {
            links.put(rel, Map.of("href", path + lastId));
        }
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }
}
