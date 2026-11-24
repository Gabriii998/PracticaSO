package service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import jakarta.json.bind.JsonbException;
import jakarta.json.stream.JsonLocation;
import jakarta.json.stream.JsonParsingException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.core.Response;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JsonBodyErrorMapperTest {

    private final JsonBodyErrorMapper mapper = new JsonBodyErrorMapper();

    private static JsonParsingException parsing() {
        return new JsonParsingException("Invalid token=EOF", (JsonLocation) null);
    }

    @Test
    @DisplayName("JSON-P parse error under the reader's ProcessingException -> 400 malformed")
    void malformedJson() {
        Response r = mapper.toResponse(new ProcessingException("Error deserializing object from entity stream.", parsing()));
        assertEquals(400, r.getStatus());
        assertEquals(Map.of("error", "malformed JSON body"), r.getEntity());
    }

    @Test
    @DisplayName("parse error wrapped by JSON-B is still reported as malformed, not invalid")
    void malformedJsonWrappedByJsonb() {
        Response r = mapper.toResponse(new ProcessingException("x", new JsonbException("Internal error", parsing())));
        assertEquals(Map.of("error", "malformed JSON body"), r.getEntity());
    }

    @Test
    @DisplayName("JSON-B binding error -> 400 invalid")
    void unbindableJson() {
        Response r = mapper.toResponse(new ProcessingException("x",
                new JsonbException("Error deserialize JSON value into type: class java.lang.Long.")));
        assertEquals(400, r.getStatus());
        assertEquals(Map.of("error", "invalid JSON body"), r.getEntity());
    }

    @Test
    @DisplayName("any other processing error stays a 500 without a client-error body")
    void otherProcessingErrorsAreServerErrors() {
        Response r = mapper.toResponse(new ProcessingException("broken stream", new java.io.IOException("reset")));
        assertEquals(500, r.getStatus());
        assertFalse(r.hasEntity());
    }

    @Test
    void processingErrorWithoutCauseIsAServerError() {
        assertEquals(500, mapper.toResponse(new ProcessingException("no cause")).getStatus());
    }
}
