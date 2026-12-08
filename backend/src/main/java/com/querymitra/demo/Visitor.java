package com.querymitra.demo;

import jakarta.servlet.http.HttpServletRequest;
import java.util.regex.Pattern;

/**
 * Who is asking, for the demo limits: their IP address and their browser's id.
 *
 * @param ip     the visitor's IP address
 * @param device the random id the browser sends in the X-QM-Device header, or null
 */
public record Visitor(String ip, String device) {

    public static final String DEVICE_HEADER = "X-QM-Device";

    /** Letters, digits and dashes, like a UUID. Anything else is ignored. */
    private static final Pattern DEVICE_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");

    public static Visitor of(HttpServletRequest request, DemoSettings settings) {
        String ip = request.getRemoteAddr();
        if (!settings.clientIpHeader().isEmpty()) {
            String header = request.getHeader(settings.clientIpHeader());
            if (header != null && !header.isBlank()) {
                ip = header.strip();
            }
        }
        String device = request.getHeader(DEVICE_HEADER);
        if (device == null || !DEVICE_ID.matcher(device).matches()) {
            device = null;
        }
        return new Visitor(ip, device);
    }
}
