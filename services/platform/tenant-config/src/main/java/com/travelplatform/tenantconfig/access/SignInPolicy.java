package com.travelplatform.tenantconfig.access;

import com.travelplatform.tenantconfig.domain.InvalidConfigException;
import java.util.regex.Pattern;

/**
 * How a bank's staff sign in to the console.
 *
 * @param sessionHours how long a console session lasts before signing in again (1 to 12)
 * @param mfaRequired  the bank's IdP must have done multi-factor sign-in (checked on the token's amr claim)
 * @param emailDomain  only work emails at this domain may be added; null allows any
 */
public record SignInPolicy(int sessionHours, boolean mfaRequired, String emailDomain) {

    private static final Pattern DOMAIN = Pattern.compile("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+");

    public static final SignInPolicy DEFAULT = new SignInPolicy(8, true, null);

    public SignInPolicy {
        if (sessionHours < 1 || sessionHours > 12) {
            throw new InvalidConfigException("Session length must be 1 to 12 hours");
        }
        if (emailDomain != null) {
            emailDomain = emailDomain.trim().toLowerCase();
            if (emailDomain.isEmpty()) {
                emailDomain = null;
            } else if (!DOMAIN.matcher(emailDomain).matches()) {
                throw new InvalidConfigException("Email domain must look like bank.example");
            }
        }
    }

    public boolean allows(String email) {
        return emailDomain == null || email.endsWith("@" + emailDomain);
    }
}
