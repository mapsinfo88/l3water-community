package com.l3water.system.web;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.metadata.form.FieldSchemaProvider;
import com.l3water.metadata.form.FormField;
import com.l3water.metadata.form.FormSchema;

@RestController
public class MetaFormController {

    private final FieldSchemaProvider provider;

    public MetaFormController(FieldSchemaProvider provider) {
        this.provider = provider;
    }

    @GetMapping("/meta/forms")
    public List<String> formIds() {
        return new ArrayList<>(provider.formIds());
    }

    @GetMapping("/meta/forms/{formId}")
    public ResponseEntity<FormView> form(@PathVariable String formId) {
        FormSchema schema = provider.get(formId);
        if (schema == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(toView(schema));
    }

    private static FormView toView(FormSchema schema) {
        List<FormView.FieldView> fields = new ArrayList<>();
        for (FormField f : schema.fields()) {
            fields.add(new FormView.FieldView(
                    f.key(),
                    f.type().wireName(),
                    f.label(),

                    f.required() ? Boolean.TRUE : null,
                    blankToNull(f.hint()),
                    Boolean.TRUE.equals(f.multiline()) ? Boolean.TRUE : null,
                    f.maxLength(),
                    blankToNull(f.unit()),
                    f.min(),
                    f.max(),
                    f.decimals(),
                    f.minCount(),
                    f.maxCount(),
                    f.autoFillFromGps(),
                    toOptions(f.options())));
        }
        return new FormView(schema.formId(), schema.title(), fields);
    }

    private static List<FormView.OptionView> toOptions(List<FormField.Option> options) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        List<FormView.OptionView> out = new ArrayList<>();
        for (FormField.Option o : options) {
            out.add(new FormView.OptionView(o.value(), o.label()));
        }
        return out;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
