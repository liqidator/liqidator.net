package net.liqidator.app.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.util.UUID;
import net.liqidator.app.core.users.UserNotFoundException;
import net.liqidator.app.core.users.UserProfile;
import net.liqidator.app.core.users.UsersFacade;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class UserDeletionTest extends UsersDatabaseTest {
    @Autowired UsersFacade users;

    @Test void findReturnsTheStoredProfile() {
        var id = users.register(UUID.randomUUID(), " ada@example.com ", " Ada ", null);

        assertThat(users.find(id)).contains(new UserProfile(id, "ada@example.com", "Ada", null));
    }

    @Test void findOfAnUnknownIdIsEmpty() {
        assertThat(users.find(UUID.randomUUID())).isEmpty();
    }

    @Test void deleteHidesTheUserButKeepsTheRow() {
        var id = users.register(UUID.randomUUID(), "gone@example.com", null, null);

        users.delete(id);

        assertThat(users.find(id)).isEmpty();
        assertThat(deletedAt(id)).isNotNull();
        assertThat(admin().sql("SELECT count(*) FROM users.app_user WHERE id = ?").param(id)
                .query(Long.class).single()).isOne();
    }

    @Test void deletingTwiceSucceedsAndKeepsTheFirstTimestamp() {
        var id = users.register(UUID.randomUUID(), "delete-twice@example.com", null, null);
        users.delete(id);
        var first = deletedAt(id);

        users.delete(id);

        assertThat(deletedAt(id)).isEqualTo(first);
    }

    @Test void deletingAnUnknownUserThrowsUserNotFound() {
        assertThatThrownBy(() -> users.delete(UUID.randomUUID())).isInstanceOf(UserNotFoundException.class);
    }

    @Test void recreatingWithTheSameAttributesGivesANewId() {
        var first = users.register(UUID.randomUUID(), "again@example.com", "Ada", "Lovelace");
        users.delete(first);

        var second = users.register(UUID.randomUUID(), "again@example.com", "Ada", "Lovelace");

        assertThat(second).isNotEqualTo(first);
        assertThat(users.find(second)).contains(new UserProfile(second, "again@example.com", "Ada", "Lovelace"));
        assertThat(users.find(first)).isEmpty();
    }

    @Test void aRetryOfADeletedRegistrationStillReturnsTheDeletedId() {
        var registrationId = UUID.randomUUID();
        var id = users.register(registrationId, "retry-deleted@example.com", null, null);
        users.delete(id);

        assertThat(users.register(registrationId, "retry-deleted@example.com", null, null)).isEqualTo(id);
        assertThat(users.find(id)).isEmpty();
    }

    private static Timestamp deletedAt(UUID id) {
        return admin().sql("SELECT deleted_at FROM users.app_user WHERE id = ?").param(id)
                .query(Timestamp.class).single();
    }
}
