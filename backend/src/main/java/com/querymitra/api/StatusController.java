package com.querymitra.api;

import com.querymitra.demo.DemoSettings;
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
    private final DemoSettings demo;

    public StatusController(StartupCheck startupCheck, DemoSettings demo) {
        this.startupCheck = startupCheck;
        this.demo = demo;
    }

    @GetMapping("/status")
    public ConnectionStatus status() {
        ConnectionStatus s = startupCheck.status();
        if (demo.enabled() && s != null) {
            // On the internet, don't show where the database is or which user we log in as.
            return new ConnectionStatus(null, 0, s.database(), null, s.sslMode(), s.tlsWarning(),
                    s.serverVersion(), s.tableCount());
        }
        return s;
    }

    @GetMapping("/schema")
    public SchemaInfo schema() {
        return startupCheck.schema();
    }
}
