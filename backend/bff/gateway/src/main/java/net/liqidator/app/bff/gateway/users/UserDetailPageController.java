package net.liqidator.app.bff.gateway.users;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import net.liqidator.app.bff.gateway.page.ActionStatus;
import net.liqidator.app.bff.gateway.page.Navigation;
import net.liqidator.app.bff.gateway.page.Refresh;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The page "user-detail" of contracts/external/users-v1.yaml. The work is the core's. */
@RestController
@RequestMapping("/api/users/v1/pages/user-detail")
class UserDetailPageController {

	private final UsersClient users;

	UserDetailPageController(UsersClient users) {
		this.users = users;
	}

	@JsonInclude(JsonInclude.Include.NON_NULL) // the contract says absent, not null
	record UserDetailPageResponse(String userId, String email, String firstName, String lastName) {
	}

	record UserDetailDeleteRequestedRequest(@NotNull @org.hibernate.validator.constraints.UUID String userId) {
	}

	record UserDetailDeleteRequestedResponse(ActionStatus status, Refresh refresh, Navigation navigation) {
	}

	@GetMapping
	UserDetailPageResponse page(@RequestParam("userId") String userId) {
		var user = users.get(uuid(userId));
		return new UserDetailPageResponse(user.getUserId(), user.getEmail(), Text.blankToNull(user.getFirstName()),
				Text.blankToNull(user.getLastName()));
	}

	@PostMapping("/actions/deleteRequested")
	UserDetailDeleteRequestedResponse deleteRequested(@Valid @RequestBody UserDetailDeleteRequestedRequest request) {
		users.delete(UUID.fromString(request.userId()));
		return new UserDetailDeleteRequestedResponse(ActionStatus.COMPLETED, Refresh.NONE,
				new Navigation("user-management", null));
	}

	private static UUID uuid(String value) {
		try {
			return UUID.fromString(value);
		}
		catch (IllegalArgumentException e) {
			throw new BadRequestException("not a UUID");
		}
	}

}
