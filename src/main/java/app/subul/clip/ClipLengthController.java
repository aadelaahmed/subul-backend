package app.subul.clip;

import java.time.Duration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public: the minutes the app shows under قصير / متوسط / طويل. Set in app.clip-lengths. */
@RestController
@Tag(name = "Clips")
class ClipLengthController {

    private final ClipLengthProperties lengths;

    ClipLengthController(ClipLengthProperties lengths) {
        this.lengths = lengths;
    }

    @GetMapping("/api/v1/clip-lengths")
    @Operation(summary = "Under shortUnderMinutes is short, over longOverMinutes is long, between is medium")
    ResponseEntity<ClipLengthProperties> lengths() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1))).body(lengths);
    }
}
