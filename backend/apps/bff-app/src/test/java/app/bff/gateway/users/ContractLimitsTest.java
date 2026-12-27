package app.bff.gateway.users;

import static org.assertj.core.api.Assertions.assertThat;

import app.bff.gateway.page.EmailAddress;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.parser.OpenAPIV3Parser;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The BFF checks the lengths that the contracts state (TECHNOLOGY-021 Section 3). */
class ContractLimitsTest {

	@Test
	void lengthsAreThoseOfTheContracts() {
		var user = "UserManagementUserSubmittedRequest";
		assertThat(maxLength("users-v1.yaml", user, "email")).isEqualTo(EmailAddress.MAX_LENGTH);
		assertThat(maxLength("users-v1.yaml", user, "firstName"))
			.isEqualTo(UserManagementPageController.MAX_NAME_LENGTH);
		assertThat(maxLength("users-v1.yaml", user, "lastName"))
			.isEqualTo(UserManagementPageController.MAX_NAME_LENGTH);
		assertThat(maxLength("identity-v1.yaml", "RegistrationEmailSubmittedRequest", "email"))
			.isEqualTo(EmailAddress.MAX_LENGTH);
	}

	private static Integer maxLength(String file, String schema, String property) {
		var api = new OpenAPIV3Parser().read(Path.of("../../../contracts/external", file).toUri().toString());
		return ((Schema<?>) api.getComponents().getSchemas().get(schema).getProperties().get(property)).getMaxLength();
	}

}
