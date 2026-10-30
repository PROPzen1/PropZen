package com.propzen.shared.codes;

import com.propzen.shared.codes.CodeProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Creates 6-digit one-time codes and the hashes stored instead of them.
 *
 * <p>A 6-digit code has only a million possibilities, so a plain hash could be reversed by trying them all.
 * The hash is therefore keyed with a server secret (HMAC-SHA256): someone who reads Redis but doesn't
 * have the secret can't work out the codes.
 */
@Component
public class OneTimeCodes {

    private static final int DIGITS = 6;
    private static final int BOUND = 1_000_000;
    private static final String ALGORITHM = "HmacSHA256";

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    public OneTimeCodes(CodeProperties properties) {
        this.key = new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    /** A random code such as {@code 048213}; leading zeros are kept. */
    public String generate() {
        return String.format("%0" + DIGITS + "d", random.nextInt(BOUND));
    }

    public String hash(String code) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(code.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", e);
        }
    }

    /** Compares in constant time, so response timing doesn't reveal how close a guess was. */
    public boolean matches(String typedCode, String storedHash) {
        if (typedCode == null || storedHash == null) {
            return false;
        }
        byte[] expected = storedHash.getBytes(StandardCharsets.UTF_8);
        byte[] actual = hash(typedCode.strip()).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }
}
