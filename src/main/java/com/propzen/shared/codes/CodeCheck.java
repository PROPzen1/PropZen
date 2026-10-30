package com.propzen.shared.codes;

/**
 * The outcome of checking a one-time code.
 *
 * @param <T> what was waiting for the code (a sign-up, a password reset)
 */
public sealed interface CodeCheck<T> {

    /** The code was right. What was waiting has been removed and can't be used again. */
    record Verified<T>(T details) implements CodeCheck<T> {
    }

    /** The code was wrong; the user may try again. */
    record WrongCode<T>(int attemptsLeft) implements CodeCheck<T> {
    }

    /** Too many wrong guesses. What was waiting has been thrown away; the user must start again. */
    record TooManyAttempts<T>() implements CodeCheck<T> {
    }

    /** Nothing is waiting under this id: it expired, was already used, or never existed. */
    record Expired<T>() implements CodeCheck<T> {
    }
}
