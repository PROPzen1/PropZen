package com.propzen.shared.codes;

import com.propzen.shared.codes.CodeProperties;
import com.propzen.shared.codes.CodeChallengeStore;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * "Park something, send a code, check the code", shared by every feature that proves a phone or email with a
 * one-time code (sign-up, password reset, admin login, and later OTP login). Each feature decides only what to park and what
 * to do once the code is right; the security rules live here, once:
 * <ul>
 *   <li>the code is stored only as a keyed hash;</li>
 *   <li>at most {@code maxAttempts} wrong guesses, counted before checking so parallel guesses all count;</li>
 *   <li>a right code can be used once, even by two requests at the same moment;</li>
 *   <li>everything expires after {@code ttl}.</li>
 * </ul>
 */
@Service
public class CodeChallenges {

    private static final int ID_BYTES = 16;
    // 16 random bytes in URL-safe Base64 without padding is always 22 characters.
    private static final Pattern ID_FORMAT = Pattern.compile("^[A-Za-z0-9_-]{22}$");

    private final CodeChallengeStore store;
    private final OneTimeCodes codes;
    private final CodeProperties properties;
    private final JsonMapper json;
    private final SecureRandom random = new SecureRandom();

    public CodeChallenges(CodeChallengeStore store, OneTimeCodes codes, CodeProperties properties, JsonMapper json) {
        this.store = store;
        this.codes = codes;
        this.properties = properties;
        this.json = json;
    }

    /** Parks {@code details} and returns a new id plus a fresh code to send. */
    public IssuedCode start(ChallengePurpose purpose, Object details) {
        String id = newId();
        String code = codes.generate();
        store.save(purpose, id, json.writeValueAsString(details), codes.hash(code), properties.ttl());
        return new IssuedCode(id, code);
    }

    /** A new code for a waiting request ("resend code"). Empty if it has expired. */
    public Optional<IssuedCode> newCode(ChallengePurpose purpose, String id) {
        if (!isWellFormed(id)) {
            return Optional.empty();
        }
        String code = codes.generate();
        return store.replaceCode(purpose, id, codes.hash(code), properties.ttl())
                ? Optional.of(new IssuedCode(id, code))
                : Optional.empty();
    }

    /** The waiting details, without using them up; for example to know where to resend the code. */
    public <T> Optional<T> peek(ChallengePurpose purpose, String id, Class<T> type) {
        return isWellFormed(id) ? store.details(purpose, id).map(value -> json.readValue(value, type)) : Optional.empty();
    }

    public <T> CodeCheck<T> verify(ChallengePurpose purpose, String id, String typedCode, Class<T> type) {
        if (!isWellFormed(id)) {
            return new CodeCheck.Expired<>();
        }
        // Count the guess before checking it, so parallel guesses are all counted.
        long attempts = store.countAttempt(purpose, id, properties.ttl());
        if (attempts > properties.maxAttempts()) {
            store.discard(purpose, id);
            return new CodeCheck.TooManyAttempts<>();
        }
        Optional<String> codeHash = store.codeHash(purpose, id);
        if (codeHash.isEmpty()) {
            store.discard(purpose, id);
            return new CodeCheck.Expired<>();
        }
        if (!codes.matches(typedCode, codeHash.get())) {
            int attemptsLeft = properties.maxAttempts() - (int) attempts;
            if (attemptsLeft == 0) {
                store.discard(purpose, id);
                return new CodeCheck.TooManyAttempts<>();
            }
            return new CodeCheck.WrongCode<>(attemptsLeft);
        }
        return store.take(purpose, id)
                .<CodeCheck<T>>map(value -> new CodeCheck.Verified<>(json.readValue(value, type)))
                .orElseGet(CodeCheck.Expired::new);
    }

    private String newId() {
        byte[] bytes = new byte[ID_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // Ids come from the browser; checking their shape stops anything odd being used as a Redis key.
    private static boolean isWellFormed(String id) {
        return id != null && ID_FORMAT.matcher(id).matches();
    }
}
