package com.l3water.examples.extensions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.l3water.metadata.form.FieldType;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExampleFieldSchemaProviderTest {
    private final ExampleFieldSchemaProvider provider = new ExampleFieldSchemaProvider();

    @Test
    void returnsSchemaInDeclaredOrder() {
        var schema = provider.get(" example_form ");

        assertEquals("example_form", schema.formId());
        assertEquals(List.of("title", "tags"), schema.fields().stream().map(f -> f.key()).toList());
        assertEquals(FieldType.MULTI_SELECT, schema.fields().get(1).type());
        assertSame(schema, provider.all().get(0));
        assertEquals(List.of("example_form"), provider.formIds());
    }

    @Test
    void unknownIdReturnsNull() {
        assertNull(provider.get("missing"));
        assertNull(provider.get(null));
    }
}
