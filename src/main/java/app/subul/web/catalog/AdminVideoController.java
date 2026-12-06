package app.subul.web.catalog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.catalog.VideoService;
import app.subul.domain.catalog.Video;
import app.subul.domain.catalog.VideoRef;

@RestController
@RequestMapping("/api/v1/admin/videos")
@Tag(name = "Admin: videos")
class AdminVideoController {

    private final VideoService videos;

    AdminVideoController(VideoService videos) {
        this.videos = videos;
    }

    record ResolveRequest(@NotBlank String url, Long sourceId) {
    }

    record ResolveResponse(Video video, Integer startSecInLink) {
    }

    @PostMapping("/resolve")
    @Operation(summary = "Find or create a video from a link and fetch its YouTube metadata")
    ResolveResponse resolve(@Valid @RequestBody ResolveRequest request) {
        VideoRef ref = VideoService.parseOrReject(request.url());
        return new ResolveResponse(videos.resolve(request.url(), request.sourceId()), ref.startSec());
    }
}
