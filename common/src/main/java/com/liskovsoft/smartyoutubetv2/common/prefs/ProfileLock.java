package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.util.Base64;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class ProfileLock {
    private ProfileLock() {}

    static String owner(Account account) {
        if (account == null) return null;
        String page = account instanceof YouTubeAccount ? ((YouTubeAccount)account).getPageIdToken() : null;
        String email = account.getEmail();
        String identity = page != null && !page.isEmpty() ? "page:" + page :
                email != null && !email.isEmpty() ? "email:" + email.trim().toLowerCase(java.util.Locale.ROOT) :
                account.getId() != 0 ? "id:" + account.getId() : "local:" + account.getName();
        try {
            return Base64.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP | Base64.URL_SAFE);
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static String encode(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        try {
            return Base64.encodeToString(salt,Base64.NO_WRAP) + "." +
                    Base64.encodeToString(derive(password,salt),Base64.NO_WRAP);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException(failure);
        }
    }

    static boolean matches(String encoded,String candidate) {
        if (candidate == null || encoded == null) return false;
        String[] parts = encoded.split("\\.");
        if (parts.length != 2) return false;
        try {
            byte[] salt = Base64.decode(parts[0],Base64.NO_WRAP);
            return salt.length == 16 && MessageDigest.isEqual(Base64.decode(parts[1],Base64.NO_WRAP),derive(candidate,salt));
        } catch (GeneralSecurityException | IllegalArgumentException invalid) {
            return false;
        }
    }

    private static byte[] derive(String password,byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(),salt,210000,160);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
