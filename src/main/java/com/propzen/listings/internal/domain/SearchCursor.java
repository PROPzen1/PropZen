package com.propzen.listings.internal.domain;

import com.propzen.listings.PublicListings.InvalidCursorException;
import com.propzen.listings.PublicSearch;
import com.propzen.listings.internal.persistence.PublicListingQueries.After;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import tools.jackson.databind.json.JsonMapper;

/**
 * The "load more" token: where the previous page ended, which search it belongs to, and how many results were
 * already shown (for the depth limit). Opaque to the browser; tampering only produces a different (or refused) page.
 *
 * @param search fingerprint of the filters and sort, so a cursor can't be reused with a different search
 * @param value  the last row's sort value
 * @param seen   results shown so far
 */
record SearchCursor(String search, String value, long id, int seen) {

    static String fingerprint(PublicSearch search) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((search.filtersOnly() + "|" + search.sort()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    String encode(JsonMapper json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.writeValueAsBytes(this));
    }

    static SearchCursor decode(String token, PublicSearch search, JsonMapper json) {
        SearchCursor cursor;
        try {
            cursor = json.readValue(Base64.getUrlDecoder().decode(token), SearchCursor.class);
        } catch (RuntimeException e) {
            throw new InvalidCursorException();
        }
        if (cursor == null || cursor.value() == null || !fingerprint(search).equals(cursor.search())) {
            throw new InvalidCursorException();
        }
        return cursor;
    }

    After after() {
        return new After(value, id);
    }
}
