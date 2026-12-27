package app.core.users.domain.model;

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

	/** Identity relies on this: what is usable can always be registered. */
	@Test
	void onlyWhatRegisterTakesIsUsable() {
		var longestName = "x".repeat(User.MAX_NAME_LENGTH);
		var longestEmail = "x".repeat(User.MAX_EMAIL_LENGTH - 2) + "@y";

		assertThat(User.usableName(" " + longestName + " ")).isEqualTo(longestName);
		assertThat(User.usableEmail(longestEmail)).isEqualTo(longestEmail);
		assertThat(User.usableDateOfBirth(LocalDate.of(1900, 1, 1), TODAY)).isEqualTo(LocalDate.of(1900, 1, 1));
		assertThat(User.usableDateOfBirth(TODAY, TODAY)).isEqualTo(TODAY);
		User.register(longestEmail, longestName, longestName, LocalDate.of(1900, 1, 1), TODAY);

		for (var name : new String[] { null, " ", longestName + "x", "a\u0000b" }) {
			assertThat(User.usableName(name)).isNull();
		}
		for (var email : new String[] { null, "ada", "x" + longestEmail }) {
			assertThat(User.usableEmail(email)).isNull();
		}
		for (var date : new LocalDate[] { null, LocalDate.of(1899, 12, 31), TODAY.plusDays(1) }) {
			assertThat(User.usableDateOfBirth(date, TODAY)).isNull();
		}
	}

}
