package io.sheldon.ai.review.webhook;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebhookSignatureVerifierTest {

    @Test
    void shouldVerifyValidGitHubSignature() {
        String payload = "{\"action\":\"opened\"}";
        String secret = "github-secret";
        String validSignature = "sha256=" + WebhookSignatureVerifier.hmacSha256Hex(payload, secret);

        assertTrue(WebhookSignatureVerifier.verifyGitHub(payload, validSignature, secret));
        assertFalse(WebhookSignatureVerifier.verifyGitHub(payload, "sha256=deadbeef", secret));
        assertFalse(WebhookSignatureVerifier.verifyGitHub(payload, null, secret));
        assertFalse(WebhookSignatureVerifier.verifyGitHub(payload, "invalid-prefix", secret));
    }

    @Test
    void shouldVerifyValidGiteaSignature() {
        String payload = "{\"ref\":\"refs/heads/main\"}";
        String secret = "gitea-secret";
        String hex = WebhookSignatureVerifier.hmacSha256Hex(payload, secret);

        assertTrue(WebhookSignatureVerifier.verifyGitea(payload, hex, secret));
        assertTrue(WebhookSignatureVerifier.verifyGitea(payload, "sha256=" + hex, secret));
        assertFalse(WebhookSignatureVerifier.verifyGitea(payload, "wrong-signature", secret));
        assertFalse(WebhookSignatureVerifier.verifyGitea(payload, "", secret));
    }

    @Test
    void shouldVerifyValidGitLabToken() {
        assertTrue(WebhookSignatureVerifier.verifyGitLab("gitlab-secret", "gitlab-secret"));
        assertFalse(WebhookSignatureVerifier.verifyGitLab("wrong-token", "gitlab-secret"));
        assertFalse(WebhookSignatureVerifier.verifyGitLab(null, "gitlab-secret"));
    }

    @Test
    void shouldAllowRequestsWhenSecretNotConfigured() {
        assertTrue(WebhookSignatureVerifier.verifyGitHub("{}", null, ""));
        assertTrue(WebhookSignatureVerifier.verifyGitea("{}", null, ""));
        assertTrue(WebhookSignatureVerifier.verifyGitLab(null, ""));
    }
}
