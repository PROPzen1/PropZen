package com.propzen.media.internal.web;

import com.propzen.media.internal.domain.UploadLinks;
import com.propzen.media.internal.storage.PhotoStorage.UploadLink;
import com.propzen.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Upload links for listing photos. The browser uploads each file straight to S3 with its link, then sends the
 * {@code uploadKey}s, in order, with the listing.
 */
@RestController
class UploadLinkController {

    private final UploadLinks uploadLinks;

    UploadLinkController(UploadLinks uploadLinks) {
        this.uploadLinks = uploadLinks;
    }

    @PostMapping("/api/v1/dealer/photos/upload-links")
    UploadLinksResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UploadLinksRequest request) {
        List<UploadLink> links = uploadLinks.create(CurrentUser.from(jwt).accountId(),
                request.files().stream().map(FileRequest::sizeBytes).toList());
        return new UploadLinksResponse(links.stream()
                .map(link -> new Upload(link.key(), link.url(), "PUT", link.headers(), link.expiresAt()))
                .toList());
    }

    record UploadLinksRequest(@NotEmpty(message = "Add at least one file.") List<@NotNull @Valid FileRequest> files) {
    }

    /**
     * @param sizeBytes the file's exact size; the link only accepts a file of this size
     */
    record FileRequest(
            @NotNull(message = "Give the file's type.")
            @Pattern(regexp = "^image/jpeg$", message = "Only JPEG photos are accepted for now.")
            String contentType,

            @NotNull(message = "Give the file's size.")
            @Positive(message = "The file is empty.")
            Long sizeBytes) {
    }

    record UploadLinksResponse(List<Upload> uploads) {
    }

    /**
     * @param uploadKey send this with the listing once the upload has finished
     * @param uploadUrl send the file's bytes here, with {@code method} and exactly these {@code headers}
     */
    record Upload(String uploadKey, String uploadUrl, String method, Map<String, String> headers, Instant expiresAt) {
    }
}
