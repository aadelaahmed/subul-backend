package app.subul.web.catalog;

import java.time.Duration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.catalog.StoredPicture;
import app.subul.application.catalog.ClipPictureService;
import app.subul.application.catalog.ClipService;
import app.subul.application.catalog.LinkPictureService;
import app.subul.domain.DomainException;

/**
 * Pictures kept on this server (doc 38). A clip's own picture: the admin sends the image file itself as the request
 * body (its type in Content-Type, e.g. image/jpeg or image/png); the server keeps a JPEG it made from it, and phones
 * load it from the path in the clip's {@code ownPicture}. A link's picture fetched for TikTok, Instagram or Facebook:
 * phones load it from the path in {@code video.thumbnailUrl}.
 */
@RestController
class ClipPictureController {

    private final ClipPictureService pictures;
    private final LinkPictureService linkPictures;

    ClipPictureController(ClipPictureService pictures, LinkPictureService linkPictures) {
        this.pictures = pictures;
        this.linkPictures = linkPictures;
    }

    @PutMapping("/api/v1/admin/clips/{id}/picture")
    @Tag(name = "Admin: clips")
    @Operation(summary = "Give a clip its own picture: the image file as the body (JPEG or PNG, at most 10 MB). "
            + "Replaces the one it had. Returns the clip, with ownPicture.")
    ClipService.AdminClip set(@PathVariable long id, @RequestBody(required = false) byte[] image,
                              HttpServletRequest request) {
        if (request.getContentLengthLong() > ClipPictureService.MAX_UPLOAD_BYTES) {
            throw DomainException.invalid("picture", "The picture is larger than 10 MB");
        }
        return pictures.set(id, image);
    }

    @DeleteMapping("/api/v1/admin/clips/{id}/picture")
    @Tag(name = "Admin: clips")
    @Operation(summary = "Take a clip's own picture away: it shows its link's picture, or Subul's, again.")
    ClipService.AdminClip remove(@PathVariable long id) {
        return pictures.remove(id);
    }

    /**
     * The picture as a JPEG. With {@code v} (as ownPicture gives it) it never changes, so phones may keep it for a
     * year: a new picture has a new {@code v}.
     */
    @GetMapping("/api/v1/clips/{id}/picture")  // no "produces": a 404 must still reach the caller as problem+json
    @Tag(name = "Clips")
    @Operation(summary = "A clip's own picture (JPEG). 404 when it has none.")
    ResponseEntity<byte[]> get(@PathVariable long id, @RequestParam(required = false) Long v) {
        return jpeg(pictures.get(id), v);
    }

    /** A TikTok, Instagram or Facebook link's picture, fetched once and kept here (doc 38). */
    @GetMapping("/api/v1/videos/{id}/picture")
    @Tag(name = "Clips")
    @Operation(summary = "A link's picture kept on this server (JPEG). 404 when it has none.")
    ResponseEntity<byte[]> videoPicture(@PathVariable long id, @RequestParam(required = false) Long v) {
        return jpeg(linkPictures.get(id), v);
    }

    private static ResponseEntity<byte[]> jpeg(StoredPicture picture, Long v) {
        CacheControl cache = v != null && v == picture.updatedAt().toInstant().toEpochMilli()
                ? CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable()
                : CacheControl.noCache();
        return ResponseEntity.ok()
                .cacheControl(cache)
                .contentType(MediaType.IMAGE_JPEG)
                .body(picture.jpeg());
    }
}
