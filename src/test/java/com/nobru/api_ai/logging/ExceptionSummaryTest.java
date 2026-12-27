package com.nobru.api_ai.logging;

import com.nobru.api_ai.api.utils.ExceptionSummary;
import com.twilio.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.ai.retry.TransientAiException;

import static org.assertj.core.api.Assertions.assertThat;

class ExceptionSummaryTest {

    private static final StackTraceElement LIBRARY_FRAME =
            new StackTraceElement("org.example.Client", "call", "Client.java", 10);
    private static final StackTraceElement APPLICATION_FRAME =
            new StackTraceElement("com.nobru.api_ai.Sample", "run", "Sample.java", 20);

    @Test
    void locationIsTheDeepestApplicationFrame() {
        RuntimeException error = new RuntimeException("free text");
        error.setStackTrace(new StackTraceElement[]{LIBRARY_FRAME, APPLICATION_FRAME});

        assertThat(ExceptionSummary.of(error)).isEqualTo("exception=java.lang.RuntimeException "
                + "rootCause=java.lang.RuntimeException at=com.nobru.api_ai.Sample.run(Sample.java:20)");
    }

    @Test
    void locationFallsBackToWhereTheRootCauseStarted() {
        IllegalStateException cause = new IllegalStateException("free text");
        cause.setStackTrace(new StackTraceElement[]{LIBRARY_FRAME});
        ApiException error = new ApiException("free text", cause);
        error.setStackTrace(new StackTraceElement[0]);

        assertThat(ExceptionSummary.of(error)).isEqualTo("exception=com.twilio.exception.ApiException "
                + "rootCause=java.lang.IllegalStateException at=org.example.Client.call(Client.java:10)");
    }

    @Test
    void providerStatusIsOmittedWhenTheMessageDoesNotStartWithOne() {
        assertThat(ExceptionSummary.of(new TransientAiException("free text 500 - more")))
                .doesNotContain("providerStatus=", "free text");
    }
}
