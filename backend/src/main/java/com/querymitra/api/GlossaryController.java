package com.querymitra.api;

import com.querymitra.glossary.Glossary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/glossary: the terms read from the glossary file, so the UI can show them. */
@RestController
@RequestMapping("/api")
public class GlossaryController {

    private final Glossary glossary;

    public GlossaryController(Glossary glossary) {
        this.glossary = glossary;
    }

    @GetMapping("/glossary")
    public Glossary glossary() {
        return glossary;
    }
}
