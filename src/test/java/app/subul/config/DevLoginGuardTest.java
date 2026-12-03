package app.subul.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Duration;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import app.subul.TestFixtures;

/** Dev login must never run against a real database (audit P2-1). */
class DevLoginGuardTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:postgresql://localhost:5432/subul",
            "jdbc:postgresql://127.0.0.1:61234/postgres?user=postgres",
            "jdbc:postgresql://[::1]:5432/subul",
            "jdbc:postgresql://LOCALHOST/subul",
            "jdbc:postgresql://user:pw@localhost:5432/subul"})
    void localDatabases(String url) {
        assertThat(DevLoginGuard.isLocalDatabase(url)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:postgresql://ep-quiet-1.eu-central-1.aws.neon.tech/subul?sslmode=require",
            "jdbc:postgresql://db:5432/subul",
            "jdbc:postgresql://localhost,replica.example.com/subul",
            "not a jdbc url"})
    void otherDatabases(String url) {
        assertThat(DevLoginGuard.isLocalDatabase(url)).isFalse();
    }

    @Test
    void unknownUrlIsNotLocal() {
        assertThat(DevLoginGuard.isLocalDatabase(null)).isFalse();
    }

    @Test
    void devLoginWithARemoteDatabaseStopsStartup() throws Exception {
        DevLoginGuard guard = new DevLoginGuard(props(true), dataSourceAt("jdbc:postgresql://ep-x.neon.tech/subul"));
        assertThatThrownBy(guard::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ep-x.neon.tech");
    }

    @Test
    void devLoginWithALocalDatabaseStarts() throws Exception {
        DevLoginGuard guard = new DevLoginGuard(props(true), dataSourceAt("jdbc:postgresql://localhost:5432/subul"));
        assertThatCode(guard::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void withDevLoginOffTheDatabaseIsNotEvenAsked() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        new DevLoginGuard(props(false), dataSource).afterPropertiesSet();
        verifyNoInteractions(dataSource);
    }

    static AppProperties props(boolean devLogin) {
        AppProperties base = TestFixtures.props();
        return new AppProperties(
                new AppProperties.Auth(TestFixtures.SECRET, Duration.ofDays(14), List.of(), List.of(), List.of(), devLogin),
                base.submissions(), base.youtube(), base.videos());
    }

    static DataSource dataSourceAt(String url) throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(meta);
        when(meta.getURL()).thenReturn(url);
        return dataSource;
    }
}
