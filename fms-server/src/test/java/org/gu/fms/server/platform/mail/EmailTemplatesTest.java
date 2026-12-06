package org.gu.fms.server.platform.mail;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailTemplatesTest {

    private final EmailTemplates templates = new EmailTemplates("https://app.example/");

    @Test
    void verificationLinkCarriesTheTokenAndUserValuesAreEscaped() {
        EmailMessage m = templates.verifySignup("a@b.cg", "<script>x</script>", "Taxis & Fils", "tok-EN_1",
                Duration.ofHours(24));
        assertEquals(EmailTemplates.SIGNUP_VERIFY, m.kind());
        assertTrue(m.text().contains("https://app.example/inscription/confirmer?token=tok-EN_1"));
        assertTrue(m.text().contains("24 heures"));
        assertFalse(m.html().contains("<script>"), "names typed by users must not become HTML");
        assertTrue(m.html().contains("&lt;script&gt;"));
        assertTrue(m.html().contains("Taxis &amp; Fils"));
    }

    @Test
    void codeIsShownInTwoGroupsAndNeverInTheSubject() {
        EmailMessage m = templates.loginCode("a@b.cg", "Jean", "004217", Duration.ofMinutes(10));
        assertTrue(m.text().contains("004 217"));
        assertTrue(m.text().contains("10 minutes"));
        assertFalse(m.subject().contains("004"));
        assertFalse(m.toString().contains("004"), "toString never prints the body");
    }

    @Test
    void resetLinkDurationReadsNaturally() {
        assertTrue(templates.passwordReset("a@b.cg", "Jean", "t", Duration.ofHours(1)).text().contains("1 heure"));
    }
}
