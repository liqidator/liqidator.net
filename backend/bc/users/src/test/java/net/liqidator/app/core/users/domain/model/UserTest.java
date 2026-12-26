package net.liqidator.app.core.users.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class UserTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

	@Test
	void generatesAnIdAndNormalisesTheProfile() {
		var user = User.register("  Ada@Example.com ", " Ada ", "   ", null, TODAY);

		assertThat(user.id()).isNotNull().isNotEqualTo(User.register("Ada@Example.com", null, null, null, TODAY).id());
		assertThat(user.email()).isEqualTo("Ada@Example.com");
		assertThat(user.firstName()).isEqualTo("Ada");
		assertThat(user.lastName()).isNull();
	}

	@Test
	void requiresAnEmailAddress() {
		for (var email : new String[] { null, "", "  ", "ada", "@example.com", "ada@", "a@b@c", "a da@example.com",
				"ada\u0000@example.com", "a".repeat(250) + "@x.io" }) {
			assertThatThrownBy(() -> User.register(email, null, null, null, TODAY)).as("email %s", email)
				.isInstanceOf(IllegalArgumentException.class);
		}
	}

	@Test
	void rejectsUnstorableNames() {
		assertThatThrownBy(() -> User.register("a@b.io", "x".repeat(101), null, null, TODAY))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> User.register("a@b.io", null, "x\u0000y", null, TODAY))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void theDateOfBirthIsFrom1900UntilToday() {
		for (var date : new LocalDate[] { null, LocalDate.of(1900, 1, 1), TODAY }) {
			assertThat(User.register("a@b.io", null, null, date, TODAY).dateOfBirth()).isEqualTo(date);
		}
		for (var date : new LocalDate[] { LocalDate.of(1899, 12, 31), TODAY.plusDays(1) }) {
			assertThatThrownBy(() -> User.register("a@b.io", null, null, date, TODAY)).as("date %s", date)
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageNotContaining(date.toString());
		}
	}

	@Test
	void personalDataIsNotPrinted() {
		assertThat(User.register("a@b.io", "Ada", "Lovelace", LocalDate.of(1990, 2, 28), TODAY).toString())
			.doesNotContain("a@b.io", "Ada", "Lovelace", "1990");
	}

}
