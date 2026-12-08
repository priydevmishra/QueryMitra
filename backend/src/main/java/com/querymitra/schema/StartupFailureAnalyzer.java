package com.querymitra.schema;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Prints a short, readable explanation instead of a long stack trace when startup is refused. */
public class StartupFailureAnalyzer extends AbstractFailureAnalyzer<StartupFailedException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, StartupFailedException cause) {
        return new FailureAnalysis(cause.getMessage(), cause.action(), cause);
    }
}
