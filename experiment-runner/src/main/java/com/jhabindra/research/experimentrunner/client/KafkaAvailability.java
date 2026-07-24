package com.jhabindra.research.experimentrunner.client;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;

public final class KafkaAvailability {

    private KafkaAvailability() {
    }

    public static boolean canConnect(String host, int port, Duration timeout) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), Math.toIntExact(timeout.toMillis()));
            return true;
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }
}
