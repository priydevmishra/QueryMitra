package com.querymitra.api;

import com.querymitra.demo.DemoLimiter;
import com.querymitra.demo.DemoSettings;
import com.querymitra.demo.Visitor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/demo: is this the public demo, and how many questions does this visitor have left. */
@RestController
@RequestMapping("/api")
public class DemoController {

    /** @param remaining questions left in the next 24 hours; -1 when there is no limit */
    public record DemoInfo(boolean enabled, int questionsPerClient, int remaining) {
    }

    private final DemoSettings settings;
    private final DemoLimiter limiter;

    public DemoController(DemoSettings settings, DemoLimiter limiter) {
        this.settings = settings;
        this.limiter = limiter;
    }

    @GetMapping("/demo")
    public DemoInfo demo(HttpServletRequest request) {
        if (!settings.enabled()) {
            return new DemoInfo(false, -1, -1);
        }
        Visitor v = Visitor.of(request, settings);
        return new DemoInfo(true, settings.questionsPerClient(), limiter.remaining(v.ip(), v.device()));
    }
}
