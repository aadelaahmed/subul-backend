package app.subul.infrastructure.linkpicture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The real runner, with a program every machine running these tests has: Java itself. (A first version set the
 * program's input to an output-only redirect and never started anything; only a real run showed it.)
 */
class CommandRunnerTest {

    static final String JAVA = ProcessHandle.current().info().command().orElse("java");

    @Test
    void runsAProgram_andGivesBackWhatItPrinted() throws Exception {
        CommandRunner.Output out = CommandRunner.PROCESS.run(List.of(JAVA, "-version"), Duration.ofSeconds(30));
        assertThat(out.exitCode()).isZero();
        assertThat(out.stdout() + out.stderr()).containsIgnoringCase("version");
    }

    @Test
    void aProgramThatIsNotThere_cannotStart() {
        assertThatThrownBy(() -> CommandRunner.PROCESS.run(List.of("no-such-program-subul"), Duration.ofSeconds(5)))
                .isInstanceOf(IOException.class);
    }

    @Test
    void anArgumentIsPassedAsIs_noShellReadsIt() throws Exception {
        // With a shell, "; echo hacked" would run a second command; here it is one odd argument Java rejects.
        CommandRunner.Output out = CommandRunner.PROCESS.run(List.of(JAVA, "-version; echo hacked"), Duration.ofSeconds(30));
        assertThat(out.exitCode()).isNotZero();
        assertThat(out.stdout()).doesNotContain("hacked");
    }
}
