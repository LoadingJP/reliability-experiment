package com.jhabindra.research.paymentservice.idempotency;

import com.jhabindra.research.paymentservice.model.PaymentRequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

public final class IdempotencyFingerprint {

    private IdempotencyFingerprint() {
    }

    public static String fingerprint(PaymentRequest request) {
        String normalizedAmount = normalizeAmount(request.amount());
        String normalizedCurrency = request.currency().trim().toUpperCase(Locale.ROOT);
        String canonical = String.join("|",
                request.accountId().trim(),
                request.merchantId().trim(),
                normalizedAmount,
                normalizedCurrency);
        return sha256Hex(canonical);
    }

    private static String normalizeAmount(BigDecimal amount) {
        BigDecimal normalized = amount.stripTrailingZeros();
        if (normalized.scale() > 2) {
            normalized = normalized.setScale(2, RoundingMode.HALF_UP);
        } else if (normalized.scale() < 2) {
            normalized = normalized.setScale(2, RoundingMode.UNNECESSARY);
        }
        return normalized.toPlainString();
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte item : hash) {
                builder.append(String.format(Locale.ROOT, "%02x", item));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
