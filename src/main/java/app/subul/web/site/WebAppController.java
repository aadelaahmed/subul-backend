package app.subul.web.site;

import java.net.URI;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The web version of the app (NEXT-TASKS N25): the Flutter web build, copied into {@code resources/static/app} by
 * subul-app's {@code build-web.bat}. Spring serves its files under {@code /app/}; this gives the page itself at
 * {@code /app/} (never cached, so a new build is picked up at once) and sends {@code /app} and {@code /admin} there.
 * The page talks to the API on the same address, so it needs no CORS setting. 404 while no build was copied in.
 */
@RestController
@Hidden
class WebAppController {

    private static final Resource INDEX = new ClassPathResource("static/app/index.html");

    @GetMapping({"/app", "/admin"})
    ResponseEntity<Void> toApp() {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/app/")).build();
    }

    @GetMapping("/app/")
    ResponseEntity<Resource> app() {
        if (!INDEX.exists()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noCache())
                .body(INDEX);
    }
}
