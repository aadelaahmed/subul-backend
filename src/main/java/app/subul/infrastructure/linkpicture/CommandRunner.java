package app.subul.infrastructure.linkpicture;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Runs a program and gives back what it printed. A seam, so tests never start a real yt-dlp. */
interface CommandRunner {

    /** What a run printed; {@code exitCode} -1 when it was stopped for taking too long. */
    record Output(int exitCode, String stdout, String stderr) {
    }

    /** @throws IOException when the program cannot be started (not installed) */
    Output run(List<String> command, Duration timeout) throws IOException, InterruptedException;

    /** The real one: no shell (each argument is passed as is), stopped after [timeout]. */
    CommandRunner PROCESS = (command, timeout) -> {
        Process process = new ProcessBuilder(command).start();
        process.getOutputStream().close();  // nothing to type in (Redirect.DISCARD is for output only)
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        // Java 17: plain daemon threads (virtual threads need 21).
        Thread outReader = reader(() -> copy(process.getInputStream(), out));
        Thread errReader = reader(() -> copy(process.getErrorStream(), err));
        boolean done = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
        if (!done) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
        outReader.join(1000);
        errReader.join(1000);
        return new Output(done ? process.exitValue() : -1, out.toString(StandardCharsets.UTF_8),
                err.toString(StandardCharsets.UTF_8));
    };

    private static Thread reader(Runnable task) {
        Thread t = new Thread(task, "yt-dlp-output");
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void copy(InputStream in, ByteArrayOutputStream to) {
        try (in) {
            in.transferTo(to);
        } catch (IOException ignored) {
            // the process was stopped: keep what was read
        }
    }
}
