package com.l3water.examples.extensions;

import com.l3water.metadata.form.FieldSchemaProvider;
import com.l3water.metadata.form.FieldType;
import com.l3water.metadata.form.FormField;
import com.l3water.metadata.form.FormSchema;
import java.util.List;
import java.util.Map;

public final class ExampleFieldSchemaProvider implements FieldSchemaProvider {
    private static final FormSchema SCHEMA = new FormSchema(
            "example_form",
            "Example form",
            List.of(
                    new FormField("title", "Title", FieldType.TEXT, true, null,
                            null, 80, null, null, null, null, null, null, null, List.of()),
                    new FormField("tags", "Tags", FieldType.MULTI_SELECT, false, null,
                            null, null, null, null, null, null, null, null, null,
                            List.of(new FormField.Option("a", "A"), new FormField.Option("b", "B")))));

    @Override
    public FormSchema get(String formId) {
        return SCHEMA.formId().equals(formId == null ? null : formId.trim()) ? SCHEMA : null;
    }

    @Override
    public List<FormSchema> all() {
        return List.of(SCHEMA);
    }

    @Override
    public List<String> formIds() {
        return List.of(SCHEMA.formId());
    }
}
