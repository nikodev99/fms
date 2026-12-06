package org.gu.fms.domain.security;

/**
 * Demande d'inscription en ligne (SaaS) : l'entreprise et son propriétaire. Le mot de passe en clair ne vit que le
 * temps de la validation ; seule son empreinte est stockée.
 */
public record SignUp(String organisationName, String fullName, String email, String phone, String password) {

    /** Évite d'écrire le mot de passe dans un journal par un {@code toString()} automatique. */
    @Override
    public String toString() {
        return "SignUp[organisationName=" + organisationName + ", fullName=" + fullName + ", email=" + email
                + ", phone=" + phone + ", password=***]";
    }
}
