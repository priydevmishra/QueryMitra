package com.querymitra.demo;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Public demo mode, for when you put QueryMitra on the internet with the sample database.
 * Off by default: on your own computer there are no limits.
 *
 * @param enabled            turn demo mode on (QM_DEMO_MODE)
 * @param questionsPerClient questions one visitor may ask in 24 hours, counted per IP address and
 *                           per browser, whichever runs out first (QM_DEMO_QUESTIONS_PER_CLIENT)
 * @param questionsPerDay    questions all visitors together may ask in 24 hours, so the AI bill has a
 *                           hard ceiling even if someone keeps changing IP address (QM_DEMO_QUESTIONS_PER_DAY)
 * @param clientIpHeader     header that holds the visitor's real IP when the app runs behind a proxy,
 *                           like CF-Connecting-IP on Render. Empty = the connection's own address
 *                           (QM_CLIENT_IP_HEADER). Only set it to a header your host overwrites,
 *                           or visitors could fake it.
 */
@ConfigurationProperties("querymitra.demo")
public record DemoSettings(boolean enabled, int questionsPerClient, int questionsPerDay, String clientIpHeader) {

    public DemoSettings {
        if (questionsPerClient < 1) {
            throw new IllegalArgumentException("QM_DEMO_QUESTIONS_PER_CLIENT must be at least 1, got " + questionsPerClient);
        }
        if (questionsPerDay < 1) {
            throw new IllegalArgumentException("QM_DEMO_QUESTIONS_PER_DAY must be at least 1, got " + questionsPerDay);
        }
        clientIpHeader = clientIpHeader == null ? "" : clientIpHeader.strip();
    }
}
