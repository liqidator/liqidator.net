package net.liqidator.app.bff.gateway.users;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.liqidator.app.bff.gateway.page.ActionStatus;
import net.liqidator.app.bff.gateway.page.EmailAddress;
import net.liqidator.app.bff.gateway.page.Navigation;
import net.liqidator.app.bff.gateway.page.Refresh;
import net.liqidator.app.contracts.users.v1.GetUserResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The page "user-management" of contracts/external/users-v1.yaml: the create form and the
 * user list. The work is the core's.
 */
@RestController
@RequestMapping("/api/users/v1/pages/user-management")
class UserManagementPageController {

	/** Required by actions whose repetition would do harm (ARCHITECTURE-016). */
	static final String IDEMPOTENCY_KEY = "Idempotency-Key";

	private final UsersClient users;

	UserManagementPageController(UsersClient users) {
		this.users = users;
	}

	@JsonInclude(JsonInclude.Include.NON_NULL) // the contract says absent, not null
	record UserSummary(String userId, String email, String firstName, String lastName) {
	}

	record UserManagementPageResponse(List<UserSummary> users) {
	}

	record UserManagementUserSubmittedRequest(@NotNull @EmailAddress String email, @Size(max = 100) String firstName,
			@Size(max = 100) String lastName) {
	}

	record UserManagementUserSubmittedResponse(ActionStatus status, Refresh refresh, Navigation navigation) {
	}

	record UserManagementDeleteRequestedRequest(@NotNull @org.hibernate.validator.constraints.UUID String userId) {
	}

	record UserManagementDeleteRequestedResponse(ActionStatus status, Refresh refresh) {
	}

	@GetMapping
	UserManagementPageResponse page() {
		return new UserManagementPageResponse(
				users.list().stream().map(UserManagementPageController::summary).toList());
	}

	@PostMapping("/actions/userSubmitted")
	UserManagementUserSubmittedResponse userSubmitted(@RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
			@Valid @RequestBody UserManagementUserSubmittedRequest request) {
		var id = users.create(uuid(idempotencyKey), request.email(), orEmpty(request.firstName()),
				orEmpty(request.lastName()));
		return new UserManagementUserSubmittedResponse(ActionStatus.COMPLETED, Refresh.NONE,
				new Navigation("user-detail", Map.of("userId", id.toString())));
	}

	@PostMapping("/actions/deleteRequested")
	UserManagementDeleteRequestedResponse deleteRequested(
			@Valid @RequestBody UserManagementDeleteRequestedRequest request) {
		users.delete(UUID.fromString(request.userId()));
		return new UserManagementDeleteRequestedResponse(ActionStatus.COMPLETED, Refresh.PAGE);
	}

	/**
	 * Only the full 36-character form: UUID.fromString alone also accepts "1-1-1-1-1".
	 */
	private static UUID uuid(String key) {
		try {
			var uuid = UUID.fromString(key);
			if (uuid.toString().equalsIgnoreCase(key)) {
				return uuid;
			}
		}
		catch (IllegalArgumentException e) {
			// reported below like every other malformed key
		}
		throw new InvalidIdempotencyKeyException();
	}

	private static UserSummary summary(GetUserResponse user) {
		return new UserSummary(user.getUserId(), user.getEmail(), Text.blankToNull(user.getFirstName()),
				Text.blankToNull(user.getLastName()));
	}

	private static String orEmpty(String value) {
		return value == null ? "" : value;
	}

}
