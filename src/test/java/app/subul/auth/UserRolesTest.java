package app.subul.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/** Authorities come from the database, not from the token's "roles" claim (audit P1-1). */
class UserRolesTest {

    final UserRepository users = mock(UserRepository.class);
    final UserRoles roles = new UserRoles(users);

    static Jwt token(String subject, String... claimedRoles) {
        return Jwt.withTokenValue("t").header("alg", "HS256").subject(subject)
                .claim("roles", java.util.List.of(claimedRoles)).build();
    }

    static java.util.List<String> names(java.util.Collection<? extends GrantedAuthority> authorities) {
        return authorities.stream().map(GrantedAuthority::getAuthority).toList();
    }

    @Test
    void anAdminInTheDatabaseIsAdmin() {
        when(users.findById(7)).thenReturn(Optional.of(new UserRepository.UserRow(7, "dev", "A", null, "admin")));
        assertThat(names(roles.convert(token("7", "USER")).getAuthorities())).containsExactly("ROLE_USER", "ROLE_ADMIN");
    }

    @Test
    void aTokenClaimingAdminForANormalUserIsNotTrusted() {
        when(users.findById(8)).thenReturn(Optional.of(new UserRepository.UserRow(8, "google", "U", null, "user")));
        assertThat(names(roles.convert(token("8", "USER", "ADMIN")).getAuthorities())).containsExactly("ROLE_USER");
    }

    @Test
    void aDeletedUsersTokenIsRejected() {
        when(users.findById(9)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> roles.convert(token("9", "USER", "ADMIN")))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void aSubjectThatIsNotAnIdIsRejected() {
        assertThatThrownBy(() -> roles.convert(token("not-a-number"))).isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void theNameOfThePrincipalIsTheUserId() {
        when(users.findById(7)).thenReturn(Optional.of(new UserRepository.UserRow(7, "dev", "A", null, "ADMIN")));
        var auth = roles.convert(token("7"));
        assertThat(auth.getName()).isEqualTo("7");
        assertThat(names(auth.getAuthorities())).contains("ROLE_ADMIN"); // role compared case-insensitively
    }
}
