package model.entities;

import jakarta.json.JsonValue;
import jakarta.json.bind.JsonbException;
import jakarta.json.bind.serializer.DeserializationContext;
import jakarta.json.bind.serializer.JsonbDeserializer;
import jakarta.json.stream.JsonParser;
import java.lang.reflect.Type;

/**
 * Accepts only the JSON literals true and false. JSON-B (Yasson) would
 * otherwise turn any string such as "yes" into false. The JsonbException
 * becomes a 400 {"error": "invalid JSON body"} through JsonBodyErrorMapper.
 */
public class StrictBooleanDeserializer implements JsonbDeserializer<Boolean> {

    @Override
    public Boolean deserialize(JsonParser parser, DeserializationContext ctx, Type rtType) {
        JsonValue value = parser.getValue();
        if (value == JsonValue.TRUE) {
            return Boolean.TRUE;
        }
        if (value == JsonValue.FALSE) {
            return Boolean.FALSE;
        }
        throw new JsonbException("Expected a JSON boolean (true or false) but got: " + value);
    }
}
