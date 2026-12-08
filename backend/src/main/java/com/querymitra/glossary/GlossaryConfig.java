package com.querymitra.glossary;

import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Loads the optional glossary file named by QM_GLOSSARY_FILE once, at startup. */
@Configuration
public class GlossaryConfig {

    private static final Logger log = LoggerFactory.getLogger(GlossaryConfig.class);

    @Bean
    public Glossary glossary(@Value("${querymitra.glossary-file:}") String file) {
        if (file == null || file.isBlank()) {
            log.info("No glossary file set (QM_GLOSSARY_FILE).");
            return Glossary.EMPTY;
        }
        Path path = resolve(file.strip());
        Glossary glossary = Glossary.load(path);
        log.info("Read {} glossary terms from {}", glossary.terms().size(), path);
        return glossary;
    }

    /**
     * A relative path is tried in the current folder, then one folder up, the same way the .env file
     * is found. So "glossary.txt" works whether you start the app from the project root or from backend/.
     */
    static Path resolve(String file) {
        Path path = Path.of(file);
        if (!Files.exists(path) && !path.isAbsolute() && Files.exists(Path.of("..").resolve(path))) {
            return Path.of("..").resolve(path);
        }
        if (!Files.exists(path)) {
            throw new Glossary.InvalidGlossaryException("The glossary file " + path.toAbsolutePath()
                    + " does not exist. Fix QM_GLOSSARY_FILE in .env, or leave it empty for no glossary.");
        }
        return path;
    }
}
