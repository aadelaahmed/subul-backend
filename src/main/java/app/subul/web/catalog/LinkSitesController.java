package app.subul.web.catalog;

import java.time.Duration;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.catalog.VideoService;
import app.subul.domain.catalog.LinkSites;

/**
 * Public: which sites are accepted for a clip's video link and for its audio link (app.videos.allowed-hosts and
 * app.videos.audio-hosts). The app reads it to tell people which field a link belongs in, so a site added on the
 * server needs no app release.
 */
@RestController
@Tag(name = "Clips")
class LinkSitesController {

    private final LinkSites sites;

    LinkSitesController(VideoService videos) {
        this.sites = videos.sites();
    }

    /** {@code ["*"]}: any site. An entry covers its subdomains; the most specific entry decides a site in both. */
    record LinkSitesResponse(List<String> video, List<String> audio) {
    }

    @GetMapping("/api/v1/link-sites")
    @Operation(summary = "Sites accepted for a clip's video link (to watch) and audio link (to listen to)")
    ResponseEntity<LinkSitesResponse> sites() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)))
                .body(new LinkSitesResponse(sites.videoHosts(), sites.audioHosts()));
    }
}
