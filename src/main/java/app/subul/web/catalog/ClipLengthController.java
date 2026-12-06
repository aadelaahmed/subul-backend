package app.subul.web.catalog;

import java.time.Duration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import app.subul.application.catalog.ClipLengthSettings;
import app.subul.domain.catalog.LengthBands;

/** Public: the minutes the app shows under قصير / متوسط / طويل. Set in app.clip-lengths. */
@RestController
@Tag(name = "Clips")
class ClipLengthController {

    private final LengthBands lengths;

    ClipLengthController(ClipLengthSettings settings) {
        this.lengths = settings.bands();
    }

    @GetMapping("/api/v1/clip-lengths")
    @Operation(summary = "Under shortUnderMinutes is short, over longOverMinutes is long, between is medium")
    ResponseEntity<LengthBands> lengths() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1))).body(lengths);
    }
}
