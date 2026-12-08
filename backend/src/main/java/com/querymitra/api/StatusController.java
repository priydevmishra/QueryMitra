package com.querymitra.api;

import com.querymitra.schema.ConnectionStatus;
import com.querymitra.schema.SchemaInfo;
import com.querymitra.schema.StartupCheck;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only endpoints for the connection status and the schema we read at startup. */
@RestController
@RequestMapping("/api")
public class StatusController {

    private final StartupCheck startupCheck;

    public StatusController(StartupCheck startupCheck) {
        this.startupCheck = startupCheck;
    }

    @GetMapping("/status")
    public ConnectionStatus status() {
        return startupCheck.status();
    }

    @GetMapping("/schema")
    public SchemaInfo schema() {
        return startupCheck.schema();
    }
}
