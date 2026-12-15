package net.liqidator.app.core.users.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class UserTest {
    @Test void generatesAnIdAndNormalisesTheProfile() {
        var user = User.register("  Ada@Example.com ", " Ada ", "   ");

        assertThat(user.id()).isNotNull().isNotEqualTo(User.register("Ada@Example.com", null, null).id());
        assertThat(user.email()).isEqualTo("Ada@Example.com");
        assertThat(user.firstName()).isEqualTo("Ada");
        assertThat(user.lastName()).isNull();
    }

    @Test void requiresAnEmailAddress() {
        for (var email : new String[] {null, "", "  ", "ada", "@example.com", "ada@", "a@b@c", "a da@example.com",
                "ada\u0000@example.com", "a".repeat(250) + "@x.io"}) {
            assertThatThrownBy(() -> User.register(email, null, null))
                    .as("email %s", email).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test void rejectsUnstorableNames() {
        assertThatThrownBy(() -> User.register("a@b.io", "x".repeat(101), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> User.register("a@b.io", null, "x\u0000y"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
