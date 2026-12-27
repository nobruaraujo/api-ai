package com.nobru.api_ai.api.utils;

import com.twilio.exception.ApiException;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.core.NestedExceptionUtils;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Describes a failure for the logs using only exception types, the code location and the provider's
 * numeric codes. Exception messages are free text, so they are left out.
 */
public final class ExceptionSummary {

    private static final String APPLICATION_PACKAGE = "com.nobru.api_ai.";
    /** Spring AI reports the HTTP status only at the start of the message, e.g. "HTTP 429 - ...". */
    private static final Pattern AI_STATUS_PREFIX = Pattern.compile("^(?:HTTP )?(\\d{3}) - ");

    private ExceptionSummary() {
    }

    public static String of(Throwable error) {
        Throwable rootCause = NestedExceptionUtils.getMostSpecificCause(error);
        return "exception=" + error.getClass().getName()
                + " rootCause=" + rootCause.getClass().getName()
                + " at=" + location(error, rootCause)
                + providerCodes(error);
    }

    /** The deepest application frame, or where the failure started when none is involved. */
    private static String location(Throwable error, Throwable rootCause) {
        return Stream.of(rootCause, error)
                .flatMap(throwable -> Arrays.stream(throwable.getStackTrace()))
                .filter(frame -> frame.getClassName().startsWith(APPLICATION_PACKAGE))
                .findFirst()
                .or(() -> Arrays.stream(rootCause.getStackTrace()).findFirst())
                .map(frame -> frame.getClassName() + "." + frame.getMethodName()
                        + "(" + frame.getFileName() + ":" + frame.getLineNumber() + ")")
                .orElse("unknown");
    }

    private static String providerCodes(Throwable error) {
        if (error instanceof ApiException twilio) {
            return (twilio.getCode() == null ? "" : " providerCode=" + twilio.getCode())
                    + (twilio.getStatusCode() == null ? "" : " providerStatus=" + twilio.getStatusCode());
        }
        if ((error instanceof TransientAiException || error instanceof NonTransientAiException)
                && error.getMessage() != null) {
            Matcher status = AI_STATUS_PREFIX.matcher(error.getMessage());
            if (status.find()) return " providerStatus=" + status.group(1);
        }
        return "";
    }
}
