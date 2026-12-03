package com.l3water.metadata.form;

import java.util.List;

public interface FieldSchemaProvider {

    FormSchema get(String formId);

    List<FormSchema> all();

    List<String> formIds();
}
