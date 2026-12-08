package io.sheldon.ai.review.webhook;

import lombok.extern.slf4j.Slf4j;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Webhook 签名校验工具
 * 支持 GitHub (X-Hub-Signature-256)、Gitea (X-Gitea-Signature)、GitLab (X-Gitlab-Token)
 *
 * @author Sheldon
 */
@Slf4j
public final class WebhookSignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String SHA256_PREFIX = "sha256=";

    private WebhookSignatureVerifier() {}

    /**
     * 校验 GitHub Webhook 签名（Header: X-Hub-Signature-256，格式: sha256=<hex>）
     */
    public static boolean verifyGitHub(String payload, String signatureHeader, String secret) {
        if (secret == null || secret.isBlank()) {
            log.warn("GitHub webhook secret not configured, skipping signature verification");
            return true;
        }
        if (signatureHeader == null || !signatureHeader.startsWith(SHA256_PREFIX)) {
            return false;
        }
        String expected = SHA256_PREFIX + hmacSha256Hex(payload, secret);
        return constantTimeEquals(expected, signatureHeader);
    }

    /**
     * 校验 Gitea Webhook 签名（Header: X-Gitea-Signature，格式: <hex>，兼容 sha256=<hex>）
     */
    public static boolean verifyGitea(String payload, String signatureHeader, String secret) {
        if (secret == null || secret.isBlank()) {
            log.warn("Gitea webhook secret not configured, skipping signature verification");
            return true;
        }
        if (signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        String provided = signatureHeader.startsWith(SHA256_PREFIX)
                ? signatureHeader.substring(SHA256_PREFIX.length())
                : signatureHeader;
        String expected = hmacSha256Hex(payload, secret);
        return constantTimeEquals(expected, provided);
    }

    /**
     * 校验 GitLab Webhook Secret Token（Header: X-Gitlab-Token）
     */
    public static boolean verifyGitLab(String tokenHeader, String secret) {
        if (secret == null || secret.isBlank()) {
            log.warn("GitLab webhook secret not configured, skipping signature verification");
            return true;
        }
        if (tokenHeader == null || tokenHeader.isBlank()) {
            return false;
        }
        return constantTimeEquals(secret, tokenHeader);
    }

    static String hmacSha256Hex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
            mac.init(keySpec);
            byte[] raw = mac.doFinal((payload != null ? payload : "").getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
