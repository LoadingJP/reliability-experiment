package com.jhabindra.research.fraudservice.web;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Simulates a hard process failure for restart-recovery experiments.
 *
 * <p><b>This controller is only active under the {@code experiment} Spring
 * profile</b> (see {@code @Profile("experiment")} below). In the default
 * profile it is not registered at all, so {@code POST /admin/kill} returns
 * 404. This must never be enabled in a normal deployment -- it exists solely
 * so the experiment scripts can trigger a genuine process-level failure
 * (connection refused / connection reset on the Payment Service side) for
 * the restart-recovery and idempotency-under-restart experiments.
 *
 * <p>Preferred practice is for the experiment scripts to control process
 * lifecycle directly (kill the OS process by PID). This endpoint is a
 * fallback for environments where the scripts cannot easily obtain the PID
 * (e.g. containerized runs), and remains behind the profile gate for that
 * reason.
 *
 * <p>Never exercised by the standard acceptance test suite -- {@code
 * System.exit} inside a JVM-shared test run would kill the test JVM itself.
 * Process-level unavailability is verified at the script/integration level,
 * not inside {@code @SpringBootTest}.
 */
@RestController
@RequestMapping("/admin")
@Profile("experiment")
public class ExperimentControlController {

    @PostMapping("/kill")
    public Map<String, String> kill() {
        Executors.newSingleThreadScheduledExecutor().schedule(
                () -> System.exit(1), 250, TimeUnit.MILLISECONDS);
        return Map.of("status", "shutting down in 250ms");
    }
}
