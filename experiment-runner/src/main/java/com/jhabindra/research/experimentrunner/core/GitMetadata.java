package com.jhabindra.research.experimentrunner.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

public final class GitMetadata {

    private GitMetadata() {
    }

    public static String commit() {
        return runGit("rev-parse", "HEAD");
    }

    public static String branch() {
        return runGit("rev-parse", "--abbrev-ref", "HEAD");
    }

    private static String runGit(String... args) {
        ProcessBuilder builder = new ProcessBuilder();
        String[] command = new String[args.length + 1];
        command[0] = "git";
        System.arraycopy(args, 0, command, 1, args.length);
        builder.command(command);
        try {
            Process process = builder.start();
            boolean finished = process.waitFor(Duration.ofSeconds(5).toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                return "unavailable";
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            return output.isBlank() ? "unavailable" : output;
        } catch (IOException ex) {
            return "unavailable";
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "interrupted";
        }
    }
}
