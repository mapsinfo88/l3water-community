package com.l3water.examples.extensions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.l3water.metadata.form.YamlFieldSchemaProvider;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class YamlFieldSchemaProviderTest {
    private final YamlFieldSchemaProvider provider =
            new YamlFieldSchemaProvider("customer/form-schema");

    @Test
    void loadsOnlyTheOverlayIndexInOrder() {
        assertEquals(List.of("example_form"), provider.formIds());
        var schema = provider.get("example_form");
        assertEquals("Example overlay", schema.title());
        assertEquals(List.of("note", "tags"), schema.fields().stream().map(f -> f.key()).toList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void preservesOptionalAttributesAndOmitsUnsetValues() {
        Map<String, Object> schema = provider.get("example_form").toMap();
        var fields = (List<Map<String, Object>>) schema.get("fields");
        Map<String, Object> note = fields.get(0);

        assertEquals(List.of("key", "type", "label", "required", "maxLength"),
                List.copyOf(note.keySet()));
        assertFalse(note.containsKey("hint"));
        assertNull(provider.get("work_repair"));
        assertTrue(fields.get(1).containsKey("options"));
    }
}
