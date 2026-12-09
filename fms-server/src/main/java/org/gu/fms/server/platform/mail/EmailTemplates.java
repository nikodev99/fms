package org.gu.fms.server.platform.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * French texts of the account e-mails. Every value that comes from a user (name, organisation) is escaped in the
 * HTML part. Links point to the web application ({@code fms.web.base-url}); the token travels in the query string
 * and is single-use and short-lived.
 */
@Component
public class EmailTemplates {

    public static final String SIGNUP_VERIFY = "SIGNUP_VERIFY";
    public static final String ACCOUNT_EXISTS = "ACCOUNT_EXISTS";
    public static final String LOGIN_CODE = "LOGIN_CODE";
    public static final String ENABLE_2FA_CODE = "ENABLE_2FA_CODE";
    public static final String TWO_FACTOR_CHANGED = "TWO_FACTOR_CHANGED";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String INVITATION = "INVITATION";
    public static final String EMAIL_CHANGE = "EMAIL_CHANGE";
    public static final String EMAIL_CHANGED = "EMAIL_CHANGED";

    private static final String SIGNATURE = "L'équipe FMS — Global Underscore";

    private final String webBaseUrl;

    public EmailTemplates(@Value("${fms.web.base-url}") String webBaseUrl) {
        this.webBaseUrl = webBaseUrl.endsWith("/") ? webBaseUrl.substring(0, webBaseUrl.length() - 1) : webBaseUrl;
    }

    public EmailMessage verifySignup(String to, String fullName, String organisationName, String token, Duration ttl) {
        String link = link("/inscription/confirmer", token);
        String text = """
                Bonjour %s,

                Pour terminer l'inscription de « %s » sur FMS, confirmez votre adresse e-mail en ouvrant ce lien :
                %s

                Le lien est valable %s. Si vous n'êtes pas à l'origine de cette inscription, ignorez ce message :
                aucun compte ne sera créé.

                %s
                """.formatted(fullName, organisationName, link, hours(ttl), SIGNATURE);
        String html = page("Confirmez votre adresse e-mail",
                "<p>Bonjour " + esc(fullName) + ",</p>"
                        + "<p>Pour terminer l'inscription de « " + esc(organisationName) + " » sur FMS, confirmez votre"
                        + " adresse e-mail.</p>"
                        + button(link, "Confirmer mon adresse")
                        + "<p class=\"muted\">Le lien est valable " + hours(ttl) + ". Si vous n'êtes pas à l'origine"
                        + " de cette inscription, ignorez ce message : aucun compte ne sera créé.</p>");
        return new EmailMessage(SIGNUP_VERIFY, to, "Confirmez votre adresse e-mail — FMS", text, html);
    }

    /** Sign-up with an address that already has an account: say so to the owner of the address only. */
    public EmailMessage accountExists(String to) {
        String login = webBaseUrl + "/connexion";
        String forgot = webBaseUrl + "/mot-de-passe/oublie";
        String text = """
                Bonjour,

                Une inscription a été demandée sur FMS avec cette adresse, mais un compte existe déjà.
                Connectez-vous : %s
                Mot de passe oublié : %s

                Si vous n'êtes pas à l'origine de cette demande, ignorez ce message.

                %s
                """.formatted(login, forgot, SIGNATURE);
        String html = page("Vous avez déjà un compte",
                "<p>Une inscription a été demandée sur FMS avec cette adresse, mais un compte existe déjà.</p>"
                        + button(login, "Me connecter")
                        + "<p><a href=\"" + esc(forgot) + "\">Mot de passe oublié ?</a></p>"
                        + "<p class=\"muted\">Si vous n'êtes pas à l'origine de cette demande, ignorez ce message.</p>");
        return new EmailMessage(ACCOUNT_EXISTS, to, "Vous avez déjà un compte FMS", text, html);
    }

    public EmailMessage loginCode(String to, String fullName, String code, Duration ttl) {
        return code(LOGIN_CODE, to, fullName, code, ttl, "Votre code de connexion FMS",
                "Voici votre code pour terminer la connexion à FMS :",
                "Si vous n'essayez pas de vous connecter, quelqu'un connaît votre mot de passe : changez-le.");
    }

    public EmailMessage enableTwoFactorCode(String to, String fullName, String code, Duration ttl) {
        return code(ENABLE_2FA_CODE, to, fullName, code, ttl, "Activez la double vérification — FMS",
                "Voici votre code pour activer la vérification en deux étapes :",
                "Si vous n'êtes pas à l'origine de cette demande, changez votre mot de passe.");
    }

    public EmailMessage twoFactorChanged(String to, String fullName, boolean enabled) {
        String state = enabled ? "activée" : "désactivée";
        String text = """
                Bonjour %s,

                La vérification en deux étapes de votre compte FMS vient d'être %s.
                Si vous n'êtes pas à l'origine de ce changement, changez votre mot de passe immédiatement :
                %s

                %s
                """.formatted(fullName, state, webBaseUrl + "/mot-de-passe/oublie", SIGNATURE);
        String html = page("Vérification en deux étapes " + state,
                "<p>Bonjour " + esc(fullName) + ",</p>"
                        + "<p>La vérification en deux étapes de votre compte FMS vient d'être <strong>" + state
                        + "</strong>.</p>"
                        + "<p class=\"muted\">Si vous n'êtes pas à l'origine de ce changement, <a href=\""
                        + esc(webBaseUrl + "/mot-de-passe/oublie") + "\">changez votre mot de passe</a>"
                        + " immédiatement.</p>");
        return new EmailMessage(TWO_FACTOR_CHANGED, to, "Vérification en deux étapes " + state + " — FMS", text, html);
    }

    public EmailMessage passwordReset(String to, String fullName, String token, Duration ttl) {
        String link = link("/mot-de-passe/nouveau", token);
        String text = """
                Bonjour %s,

                Pour choisir un nouveau mot de passe FMS, ouvrez ce lien :
                %s

                Le lien est valable %s et ne sert qu'une fois. Si vous n'avez rien demandé, ignorez ce message :
                votre mot de passe reste inchangé.

                %s
                """.formatted(fullName, link, minutes(ttl), SIGNATURE);
        String html = page("Nouveau mot de passe",
                "<p>Bonjour " + esc(fullName) + ",</p>"
                        + "<p>Pour choisir un nouveau mot de passe FMS :</p>"
                        + button(link, "Choisir un nouveau mot de passe")
                        + "<p class=\"muted\">Le lien est valable " + minutes(ttl) + " et ne sert qu'une fois. Si vous"
                        + " n'avez rien demandé, ignorez ce message : votre mot de passe reste inchangé.</p>");
        return new EmailMessage(PASSWORD_RESET, to, "Nouveau mot de passe — FMS", text, html);
    }

    public EmailMessage passwordChanged(String to, String fullName) {
        String text = """
                Bonjour %s,

                Le mot de passe de votre compte FMS vient d'être changé et vos sessions ouvertes ont été fermées.
                Si vous n'êtes pas à l'origine de ce changement, contactez Global Underscore sans attendre.

                %s
                """.formatted(fullName, SIGNATURE);
        String html = page("Mot de passe changé",
                "<p>Bonjour " + esc(fullName) + ",</p>"
                        + "<p>Le mot de passe de votre compte FMS vient d'être changé et vos sessions ouvertes ont été"
                        + " fermées.</p>"
                        + "<p class=\"muted\">Si vous n'êtes pas à l'origine de ce changement, contactez Global"
                        + " Underscore sans attendre.</p>");
        return new EmailMessage(PASSWORD_CHANGED, to, "Votre mot de passe a été changé — FMS", text, html);
    }

    /** Invitation of a member: the link opens the page where the invitee chooses his name and password. */
    public EmailMessage invitation(String to, String inviterName, String organisationName, String roleLabel,
                                   String token, Duration ttl) {
        String link = link("/invitation", token);
        String text = """
                Bonjour,

                %s vous invite à rejoindre « %s » sur FMS en tant que %s.
                Pour accepter et choisir votre mot de passe, ouvrez ce lien :
                %s

                Le lien est valable %s. Si vous ne connaissez pas cette entreprise, ignorez ce message.

                %s
                """.formatted(inviterName, organisationName, roleLabel, link, hours(ttl), SIGNATURE);
        String html = page("Invitation sur FMS",
                "<p>Bonjour,</p>"
                        + "<p>" + esc(inviterName) + " vous invite à rejoindre « " + esc(organisationName)
                        + " » sur FMS en tant que <strong>" + esc(roleLabel) + "</strong>.</p>"
                        + button(link, "Accepter l'invitation")
                        + "<p class=\"muted\">Le lien est valable " + hours(ttl) + ". Si vous ne connaissez pas cette"
                        + " entreprise, ignorez ce message.</p>");
        return new EmailMessage(INVITATION, to, "Invitation à rejoindre " + organisationName + " — FMS", text, html);
    }

    /** Sent to the NEW address: it becomes the sign-in address once the link is opened. */
    public EmailMessage emailChange(String to, String fullName, String token, Duration ttl) {
        String link = link("/profil/email", token);
        String text = """
                Bonjour %s,

                Pour utiliser cette adresse avec votre compte FMS, ouvrez ce lien :
                %s

                Le lien est valable %s. Si vous n'avez rien demandé, ignorez ce message.

                %s
                """.formatted(fullName, link, minutes(ttl), SIGNATURE);
        String html = page("Confirmez votre nouvelle adresse",
                "<p>Bonjour " + esc(fullName) + ",</p>"
                        + "<p>Pour utiliser cette adresse avec votre compte FMS :</p>"
                        + button(link, "Confirmer cette adresse")
                        + "<p class=\"muted\">Le lien est valable " + minutes(ttl) + ". Si vous n'avez rien demandé,"
                        + " ignorez ce message.</p>");
        return new EmailMessage(EMAIL_CHANGE, to, "Confirmez votre nouvelle adresse — FMS", text, html);
    }

    /** Sent to the OLD address once the change is done. */
    public EmailMessage emailChanged(String to, String fullName, String newEmail) {
        String text = """
                Bonjour %s,

                L'adresse de connexion de votre compte FMS est désormais %s.
                Si vous n'êtes pas à l'origine de ce changement, contactez Global Underscore sans attendre.

                %s
                """.formatted(fullName, newEmail, SIGNATURE);
        String html = page("Adresse e-mail changée",
                "<p>Bonjour " + esc(fullName) + ",</p>"
                        + "<p>L'adresse de connexion de votre compte FMS est désormais <strong>" + esc(newEmail)
                        + "</strong>.</p>"
                        + "<p class=\"muted\">Si vous n'êtes pas à l'origine de ce changement, contactez Global"
                        + " Underscore sans attendre.</p>");
        return new EmailMessage(EMAIL_CHANGED, to, "Votre adresse e-mail a été changée — FMS", text, html);
    }

    // ------------------------------------------------------------------ helpers

    private EmailMessage code(String kind, String to, String fullName, String code, Duration ttl, String subject,
                              String intro, String warning) {
        String spaced = code.substring(0, 3) + " " + code.substring(3);
        String text = """
                Bonjour %s,

                %s

                    %s

                Il est valable %s. Ne le communiquez à personne : FMS ne vous le demandera jamais par téléphone.
                %s

                %s
                """.formatted(fullName, intro, spaced, minutes(ttl), warning, SIGNATURE);
        String html = page(subject,
                "<p>Bonjour " + esc(fullName) + ",</p><p>" + esc(intro) + "</p>"
                        + "<p class=\"code\">" + spaced + "</p>"
                        + "<p class=\"muted\">Il est valable " + minutes(ttl) + ". Ne le communiquez à personne : FMS"
                        + " ne vous le demandera jamais par téléphone. " + esc(warning) + "</p>");
        return new EmailMessage(kind, to, subject, text, html);
    }

    private String link(String path, String token) {
        return webBaseUrl + path + "?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    private static String button(String href, String label) {
        return "<p><a class=\"button\" href=\"" + esc(href) + "\">" + esc(label) + "</a></p>"
                + "<p class=\"muted small\">Ou copiez ce lien : " + esc(href) + "</p>";
    }

    private static String page(String title, String body) {
        return """
                <!doctype html>
                <html lang="fr"><head><meta charset="utf-8"><title>%s</title>
                <style>
                  body { margin:0; padding:24px; background:#f4f6f9; font-family:Segoe UI,Roboto,Arial,sans-serif;
                         color:#1d2430; }
                  .card { max-width:520px; margin:0 auto; background:#fff; border-radius:8px; padding:28px;
                          border:1px solid #dde2ea; }
                  h1 { font-size:18px; margin:0 0 16px; color:#0f2a4a; }
                  .button { display:inline-block; background:#1d5bb8; color:#fff !important; padding:10px 18px;
                            border-radius:6px; text-decoration:none; font-weight:600; }
                  .code { font-size:28px; font-weight:700; letter-spacing:6px; color:#0f2a4a; margin:20px 0; }
                  .muted { color:#667085; font-size:13px; } .small { font-size:12px; word-break:break-all; }
                </style></head>
                <body><div class="card"><h1>%s</h1>%s<p class="muted">%s</p></div></body></html>
                """.formatted(esc(title), esc(title), body, esc(SIGNATURE));
    }

    private static String hours(Duration d) {
        long h = d.toHours();
        if (h >= 48 && h % 24 == 0) {
            return h / 24 + " jours";
        }
        return h <= 1 ? "1 heure" : h + " heures";
    }

    private static String minutes(Duration d) {
        long m = d.toMinutes();
        return m >= 60 && m % 60 == 0 ? hours(d) : m + " minutes";
    }

    static String esc(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (char c : value.toCharArray()) {
            switch (c) {
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '&' -> out.append("&amp;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
