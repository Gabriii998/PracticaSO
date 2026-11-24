package service;

import jakarta.json.bind.JsonbException;
import jakarta.json.stream.JsonParsingException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Request bodies that are not valid JSON, or whose values cannot be bound to the
 * expected type, are client errors: 400 with the contract body {"error": ...}
 * instead of the container's 500 page.
 *
 * Jersey's JSON-B reader reports those failures as a ProcessingException whose
 * cause is the JSON-P/JSON-B exception, and Jersey only looks up a mapper for
 * that ProcessingException. Any other ProcessingException is still a server
 * error: it is logged and answered with 500.
 */
@Provider
public class JsonBodyErrorMapper implements ExceptionMapper<ProcessingException> {

    static final String MALFORMED = "malformed JSON body";
    static final String INVALID = "invalid JSON body";

    private static final Logger LOGGER = Logger.getLogger(JsonBodyErrorMapper.class.getName());

    @Override
    public Response toResponse(ProcessingException exception) {
        if (hasCause(exception, JsonParsingException.class)) {
            return PromptFacadeREST.badRequest(MALFORMED);
        }
        if (hasCause(exception, JsonbException.class)) {
            return PromptFacadeREST.badRequest(INVALID);
        }
        LOGGER.log(Level.SEVERE, "Unexpected JAX-RS processing error", exception);
        return Response.serverError().build();
    }

    private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
